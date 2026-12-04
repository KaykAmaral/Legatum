-- Country catalogue and rule parameters are data. New cases snapshot the exact versions used.
CREATE TABLE demo_country_jurisdictions (
    country_code char(2) PRIMARY KEY CHECK (country_code ~ '^[A-Z]{2}$'),
    country_name varchar(100) NOT NULL,
    currency char(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    rule_code char(1) NOT NULL CHECK (rule_code ~ '^[A-Z0-9]$'),
    active boolean NOT NULL DEFAULT true
);
INSERT INTO demo_country_jurisdictions(country_code,country_name,currency,rule_code) VALUES
    ('BR','Brasil','USD','A'),('FR','França','EUR','B'),('DE','Alemanha','EUR','C');

UPDATE jurisdiction_rules SET configuration=configuration || jsonb_build_object('requiredDocumentCount',
    CASE code WHEN 'A' THEN 5 WHEN 'B' THEN 3 ELSE 2 END,'requiresFiscalOpinion',
    COALESCE((configuration->>'requiresFiscalOpinion')::boolean,false)) WHERE code IN ('A','B','C');
ALTER TABLE jurisdiction_rules DROP CONSTRAINT jurisdiction_rules_code_check;
ALTER TABLE jurisdiction_rules ADD CONSTRAINT jurisdiction_rules_code_check CHECK (code ~ '^[A-Z0-9]$');
ALTER TABLE jurisdiction_rules ADD CONSTRAINT demo_rule_parameters_check CHECK (
    configuration = '{}'::jsonb OR (
        (configuration->>'requiredDocumentCount')::integer BETWEEN 2 AND 5 AND
        (configuration->>'majorityAge')::integer BETWEEN 1 AND 120 AND
        (configuration->>'requiresFiscalOpinion')::boolean IS NOT NULL));
ALTER TABLE portfolios DROP CONSTRAINT portfolios_jurisdiction_code_check;
ALTER TABLE portfolios ADD CONSTRAINT portfolios_jurisdiction_code_check CHECK (jurisdiction_code ~ '^[A-Z0-9]$');
ALTER TABLE portfolios ADD COLUMN structure_country_code char(2);
UPDATE portfolios SET structure_country_code=CASE jurisdiction_code WHEN 'A' THEN 'BR'
    WHEN 'B' THEN 'FR' WHEN 'C' THEN 'DE' END WHERE structure_country_code IS NULL;
ALTER TABLE demo_custom_families DROP CONSTRAINT demo_custom_families_country_code_check;
ALTER TABLE demo_custom_families ADD CONSTRAINT demo_custom_families_country_code_check CHECK (country_code ~ '^[A-Z]{2}$');
ALTER TABLE succession_cases DROP CONSTRAINT succession_cases_required_document_count_check;
ALTER TABLE succession_cases ADD CONSTRAINT succession_cases_required_document_count_check CHECK (required_document_count BETWEEN 2 AND 5);

ALTER TABLE demo_beneficiary_cases ADD COLUMN structure_rule_id uuid REFERENCES jurisdiction_rules(id),
    ADD COLUMN beneficiary_rule_id uuid REFERENCES jurisdiction_rules(id),
    ADD COLUMN rule_explanation text;
UPDATE demo_beneficiary_cases SET structure_rule_id=rule_id,beneficiary_rule_id=rule_id,
    rule_explanation='Parâmetros preservados do processo anterior à configuração por país.';
ALTER TABLE demo_beneficiary_cases ALTER COLUMN structure_rule_id SET NOT NULL,
    ALTER COLUMN beneficiary_rule_id SET NOT NULL,
    ALTER COLUMN rule_explanation SET NOT NULL;

CREATE OR REPLACE FUNCTION snapshot_demo_case_requirements() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE structure_rule jurisdiction_rules%ROWTYPE;
DECLARE beneficiary_rule jurisdiction_rules%ROWTYPE;
DECLARE beneficiary_country char(2);
DECLARE structure_country char(2);
DECLARE beneficiary_code char(1);
BEGIN
    SELECT * INTO STRICT structure_rule FROM jurisdiction_rules WHERE id=NEW.rule_id;
    SELECT country_code INTO STRICT beneficiary_country FROM users
        WHERE session_id=NEW.session_id AND id=NEW.beneficiary_id;
    SELECT rule_code INTO beneficiary_code FROM demo_country_jurisdictions
        WHERE country_code=beneficiary_country AND active;
    IF beneficiary_code IS NULL THEN RAISE EXCEPTION 'No active jurisdiction for beneficiary country %',beneficiary_country; END IF;
    SELECT * INTO beneficiary_rule FROM jurisdiction_rules WHERE code=beneficiary_code
        AND effective_from<=NOW() ORDER BY effective_from DESC,version DESC LIMIT 1;
    IF beneficiary_rule.id IS NULL THEN RAISE EXCEPTION 'No effective rule for beneficiary country %',beneficiary_country; END IF;
    SELECT structure_country_code INTO structure_country FROM portfolios
        WHERE session_id=NEW.session_id AND id=NEW.portfolio_id;
    IF structure_country IS NULL THEN
        SELECT country_code INTO structure_country FROM demo_country_jurisdictions
            WHERE rule_code=structure_rule.code AND active ORDER BY country_code LIMIT 1;
    END IF;
    IF structure_country IS NULL THEN RAISE EXCEPTION 'No structure country for rule %',structure_rule.code; END IF;
    NEW.required_document_count := GREATEST((structure_rule.configuration->>'requiredDocumentCount')::smallint,
        (beneficiary_rule.configuration->>'requiredDocumentCount')::smallint);
    NEW.required_confirmations := GREATEST(structure_rule.required_confirmations,beneficiary_rule.required_confirmations);
    NEW.contest_period_hours := GREATEST(structure_rule.contest_period_hours,beneficiary_rule.contest_period_hours);
    NEW.requires_analyst_review := structure_rule.requires_analyst_review OR beneficiary_rule.requires_analyst_review;
    NEW.requires_fiscal_opinion := (structure_rule.configuration->>'requiresFiscalOpinion')::boolean
        OR (beneficiary_rule.configuration->>'requiresFiscalOpinion')::boolean;
    NEW.redemption_penalty := GREATEST(structure_rule.redemption_penalty,beneficiary_rule.redemption_penalty);
    NEW.majority_age := GREATEST((structure_rule.configuration->>'majorityAge')::smallint,
        (beneficiary_rule.configuration->>'majorityAge')::smallint);
    NEW.structure_country_code := structure_country;
    NEW.beneficiary_country_code := beneficiary_country;
    NEW.structure_rule_id := structure_rule.id;
    NEW.beneficiary_rule_id := beneficiary_rule.id;
    NEW.rule_explanation := format('Maior exigência por aspecto entre %s (regra %s v%s) e %s (regra %s v%s): %s documentos, %s confirmações, %s horas de contestação, revisão humana %s, parecer fiscal %s, penalidade fictícia %s%% e maioridade %s anos.',
        structure_country,structure_rule.code,structure_rule.version,beneficiary_country,beneficiary_rule.code,beneficiary_rule.version,
        NEW.required_document_count,NEW.required_confirmations,NEW.contest_period_hours,
        CASE WHEN NEW.requires_analyst_review THEN 'exigida' ELSE 'dispensada' END,
        CASE WHEN NEW.requires_fiscal_opinion THEN 'exigido' ELSE 'dispensado' END,
        NEW.redemption_penalty,NEW.majority_age);
    RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION initialize_demo_cases() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target uuid;
BEGIN
    IF TG_TABLE_NAME='demo_workflows' THEN target := NEW.portfolio_id;
    ELSE
        SELECT w.portfolio_id INTO target FROM succession_plans sp
          JOIN demo_workflows w ON w.portfolio_id=sp.portfolio_id WHERE sp.id=NEW.plan_id;
    END IF;
    INSERT INTO demo_beneficiary_cases(session_id,portfolio_id,beneficiary_id,rule_id)
        SELECT p.session_id,p.id,pb.beneficiary_id,
          (SELECT id FROM jurisdiction_rules WHERE code=p.jurisdiction_code AND effective_from<=NOW()
           ORDER BY effective_from DESC,version DESC LIMIT 1)
        FROM portfolios p JOIN succession_plans sp ON sp.portfolio_id=p.id AND sp.status='ACTIVE'
        JOIN plan_beneficiaries pb ON pb.plan_id=sp.id WHERE p.id=target
        ON CONFLICT DO NOTHING;
    RETURN NEW;
END $$;

-- Parameters are snapshotted per beneficiary so a later rule change cannot alter an open case.
ALTER TABLE users ADD COLUMN date_of_birth date;
UPDATE jurisdiction_rules SET configuration = configuration || jsonb_build_object('majorityAge',
    CASE code WHEN 'A' THEN 18 ELSE 21 END) WHERE code IN ('A','B','C');

ALTER TABLE demo_beneficiary_cases
    ADD COLUMN legacy_age_unknown boolean NOT NULL DEFAULT true,
    ADD COLUMN required_document_count smallint,
    ADD COLUMN required_confirmations smallint,
    ADD COLUMN contest_period_hours integer,
    ADD COLUMN requires_analyst_review boolean,
    ADD COLUMN requires_fiscal_opinion boolean,
    ADD COLUMN redemption_penalty numeric(7,4),
    ADD COLUMN majority_age smallint,
    ADD COLUMN structure_country_code char(2),
    ADD COLUMN beneficiary_country_code char(2);

-- Existing cases retain the requirements of the jurisdiction already attached to them.
UPDATE demo_beneficiary_cases c SET
    required_document_count = CASE r.code WHEN 'A' THEN 5 WHEN 'B' THEN 3 ELSE 2 END,
    required_confirmations = r.required_confirmations,
    contest_period_hours = r.contest_period_hours,
    requires_analyst_review = r.requires_analyst_review,
    requires_fiscal_opinion = COALESCE((r.configuration->>'requiresFiscalOpinion')::boolean, false),
    redemption_penalty = r.redemption_penalty,
    majority_age = COALESCE((r.configuration->>'majorityAge')::smallint, 18),
    structure_country_code = CASE r.code WHEN 'A' THEN 'BR' WHEN 'B' THEN 'FR' ELSE 'DE' END,
    beneficiary_country_code = u.country_code
FROM jurisdiction_rules r, users u
WHERE r.id=c.rule_id AND u.session_id=c.session_id AND u.id=c.beneficiary_id;

ALTER TABLE demo_beneficiary_cases
    ALTER COLUMN required_document_count SET NOT NULL,
    ALTER COLUMN required_confirmations SET NOT NULL,
    ALTER COLUMN contest_period_hours SET NOT NULL,
    ALTER COLUMN requires_analyst_review SET NOT NULL,
    ALTER COLUMN requires_fiscal_opinion SET NOT NULL,
    ALTER COLUMN redemption_penalty SET NOT NULL,
    ALTER COLUMN majority_age SET NOT NULL,
    ALTER COLUMN structure_country_code SET NOT NULL,
    ALTER COLUMN beneficiary_country_code SET NOT NULL;
ALTER TABLE demo_beneficiary_cases ALTER COLUMN legacy_age_unknown SET DEFAULT false;

CREATE FUNCTION snapshot_demo_case_requirements() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE structure_rule jurisdiction_rules%ROWTYPE;
DECLARE beneficiary_rule jurisdiction_rules%ROWTYPE;
DECLARE beneficiary_country char(2);
DECLARE beneficiary_code char(1);
BEGIN
    SELECT * INTO STRICT structure_rule FROM jurisdiction_rules WHERE id=NEW.rule_id;
    SELECT country_code INTO STRICT beneficiary_country FROM users
        WHERE session_id=NEW.session_id AND id=NEW.beneficiary_id;
    beneficiary_code := CASE beneficiary_country WHEN 'BR' THEN 'A' WHEN 'FR' THEN 'B'
        WHEN 'DE' THEN 'C' ELSE structure_rule.code END;
    SELECT * INTO beneficiary_rule FROM jurisdiction_rules WHERE code=beneficiary_code
        AND effective_from<=NOW() ORDER BY version DESC LIMIT 1;
    IF beneficiary_rule.id IS NULL THEN beneficiary_rule := structure_rule; END IF;
    NEW.required_document_count := GREATEST(
        CASE structure_rule.code WHEN 'A' THEN 5 WHEN 'B' THEN 3 ELSE 2 END,
        CASE beneficiary_rule.code WHEN 'A' THEN 5 WHEN 'B' THEN 3 ELSE 2 END);
    NEW.required_confirmations := GREATEST(structure_rule.required_confirmations,beneficiary_rule.required_confirmations);
    NEW.contest_period_hours := GREATEST(structure_rule.contest_period_hours,beneficiary_rule.contest_period_hours);
    NEW.requires_analyst_review := structure_rule.requires_analyst_review OR beneficiary_rule.requires_analyst_review;
    NEW.requires_fiscal_opinion := COALESCE((structure_rule.configuration->>'requiresFiscalOpinion')::boolean,false)
        OR COALESCE((beneficiary_rule.configuration->>'requiresFiscalOpinion')::boolean,false);
    NEW.redemption_penalty := GREATEST(structure_rule.redemption_penalty,beneficiary_rule.redemption_penalty);
    NEW.majority_age := GREATEST((structure_rule.configuration->>'majorityAge')::smallint,
        (beneficiary_rule.configuration->>'majorityAge')::smallint);
    NEW.structure_country_code := CASE structure_rule.code WHEN 'A' THEN 'BR' WHEN 'B' THEN 'FR' ELSE 'DE' END;
    NEW.beneficiary_country_code := beneficiary_country;
    RETURN NEW;
END $$;
CREATE TRIGGER demo_case_requirements BEFORE INSERT ON demo_beneficiary_cases
FOR EACH ROW EXECUTE FUNCTION snapshot_demo_case_requirements();

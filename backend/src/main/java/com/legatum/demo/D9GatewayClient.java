package com.legatum.demo;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class D9GatewayClient {
    record Transfer(UUID operationId,String type,String amount,String currency,String structureCountry,
            String beneficiaryCountry,String recipientWallet) {}
    record Result(String status,String transactionReference,String code,String reason) {}
    record Reconciliation(Transfer transfer,String transactionReference) {}

    private final URI base;
    private final String token;
    private final ObjectMapper json;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    D9GatewayClient(@Value("${D9_GATEWAY_URL:}") String url,@Value("${D9_GATEWAY_TOKEN:}") String token,
            ObjectMapper json) {
        this.base=url.isBlank()?null:URI.create(url.endsWith("/")?url:url+"/");
        if(base!=null && !("https".equals(base.getScheme()) ||
                "http".equals(base.getScheme()) && ("localhost".equals(base.getHost()) || "127.0.0.1".equals(base.getHost())))
                || base!=null && (base.getUserInfo()!=null || base.getQuery()!=null || base.getFragment()!=null))
            throw new IllegalArgumentException("D9_GATEWAY_URL deve usar HTTPS ou loopback local");
        this.token=token;
        this.json=json;
    }

    boolean enabled() { return base!=null && !token.isBlank(); }

    Result submit(Transfer transfer) { return call("operations",transfer); }
    Result reconcile(Transfer transfer,String reference) {
        if(reference==null || !reference.matches("0x[0-9a-fA-F]{64}")) throw unavailable();
        return call("operations/reconcile",new Reconciliation(transfer,reference));
    }

    private Result call(String path,Object body) {
        if(!enabled()) throw unavailable();
        try {
            var builder=HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(15))
                    .header("Authorization","Bearer "+token).header("Accept","application/json");
            builder.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            var response=http.send(builder.build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200) throw unavailable();
            var result=json.readValue(response.body(),Result.class);
            if(result.status()==null || !java.util.Set.of("PENDING","BLOCKED","CONFIRMED","RECONCILIATION_REQUIRED").contains(result.status())
                    || "CONFIRMED".equals(result.status()) && (result.transactionReference()==null
                        || !result.transactionReference().matches("0x[0-9a-fA-F]{64}"))
                    || "PENDING".equals(result.status()) && (result.transactionReference()==null
                        || !result.transactionReference().matches("0x[0-9a-fA-F]{64}"))
                    || "BLOCKED".equals(result.status()) && (result.code()==null
                        || !result.code().matches("[A-Z0-9_]{1,60}") || result.reason()==null
                        || result.reason().isBlank() || result.reason().length()>500
                        || result.reason().chars().anyMatch(Character::isISOControl)))
                throw unavailable();
            return result;
        } catch (ResponseStatusException e) { throw e; }
        catch (Exception e) { throw unavailable(); }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Integração D9 indisponível; nenhuma parcela foi debitada");
    }
}

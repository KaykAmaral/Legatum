package com.legatum.demo;

import static org.junit.jupiter.api.Assertions.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class D9GatewayClientTest {
    private static D9GatewayClient.Transfer transfer() {
        return new D9GatewayClient.Transfer(UUID.randomUUID(),"PORTABILITY","10.00","USD","BR","FR",
                "0x3c44cdddb6a900fa2b585dd299e03d12fa4293bc");
    }

    @Test void gatewayFailureDoesNotBecomeConfirmation() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/operations",exchange->{
            exchange.sendResponseHeaders(503,-1);exchange.close();
        });
        server.start();
        try {
            var client=new D9GatewayClient("http://127.0.0.1:"+server.getAddress().getPort(),"test",new ObjectMapper());
            assertThrows(ResponseStatusException.class,()->client.submit(transfer()));
        } finally { server.stop(0); }
    }

    @Test void sendsOnlyTechnicalFieldsAndReadsPortugueseBlock() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/operations",exchange->{
            assertEquals("Bearer test",exchange.getRequestHeaders().getFirst("Authorization"));
            var request=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            assertTrue(request.contains("operationId"));
            assertFalse(request.contains("beneficiaryName"));
            assertFalse(request.contains("document"));
            var body="{\"status\":\"BLOCKED\",\"transactionReference\":null,\"code\":\"WALLET_NOT_APPROVED\",\"reason\":\"Carteira não aprovada\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200,body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var client=new D9GatewayClient("http://127.0.0.1:"+server.getAddress().getPort(),"test",new ObjectMapper());
            assertEquals("Carteira não aprovada",client.submit(transfer()).reason());
        } finally { server.stop(0); }
    }
}

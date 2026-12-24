package com.aurenor.cash.config;

import com.aurenor.cash.adapter.clients.Integrations;
import com.aurenor.cash.adapter.memory.InMemoryStores;
import com.aurenor.cash.bulk.BulkFileParser;
import com.aurenor.cash.bulk.BulkPaymentService;
import com.aurenor.cash.sweep.SweepEngine;
import com.aurenor.cash.sweep.SweepService;
import com.aurenor.cash.virtualaccount.VirtualAccountService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Clock;

/**
 * Wires the framework-free core. {@code aurenor.cash.integrations=stub} (default) runs standalone;
 * {@code live} calls core-ledger and payments-hub.
 */
@Configuration
public class CashConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    VirtualAccountService virtualAccountService(Clock clock) {
        return new VirtualAccountService(new InMemoryStores.VirtualAccounts(), clock);
    }

    @Bean
    SweepService.Ledger ledger(RestClient.Builder http, @Value("${aurenor.cash.integrations:stub}") String mode,
                               @Value("${aurenor.cash.ledger-url:http://localhost:8081}") String ledgerUrl) {
        if ("live".equalsIgnoreCase(mode)) {
            return new Integrations.LedgerClient(http.clone().baseUrl(ledgerUrl).build());
        }
        return new Integrations.StubLedger();
    }

    @Bean
    BulkPaymentService.PaymentGateway paymentGateway(RestClient.Builder http,
                                                     @Value("${aurenor.cash.integrations:stub}") String mode,
                                                     @Value("${aurenor.cash.payments-url:http://localhost:8080}") String paymentsUrl) {
        if ("live".equalsIgnoreCase(mode)) {
            return new Integrations.PaymentsHubClient(http.clone().baseUrl(paymentsUrl).build(),
                    "Ironleaf Robotics Inc");
        }
        return new Integrations.StubPaymentGateway();
    }

    @Bean
    SweepService sweepService(SweepService.Ledger ledger) {
        return new SweepService(new InMemoryStores.SweepRules(), ledger, new SweepEngine());
    }

    @Bean
    BulkPaymentService bulkPaymentService(BulkPaymentService.PaymentGateway gateway, Clock clock) {
        return new BulkPaymentService(new BulkFileParser(), new InMemoryStores.Batches(), gateway, clock);
    }
}

package com.aurenor.cash.adapter.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the service with stub integrations (no core-ledger or payments-hub needed). */
@SpringBootTest
@AutoConfigureMockMvc
class CashApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void opensVirtualAccountAndReconcilesCredit() throws Exception {
        String created = mvc.perform(post("/api/v1/virtual-accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"CUST-1005\",\"masterAccountNumber\":\"4001002005\",\"clientReference\":\"IRL-0042\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String number = JsonPath.read(created, "$.number");

        mvc.perform(post("/api/v1/inbound-credits").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"IN-77\",\"beneficiaryAccount\":\"" + number + "\",\"amount\":1250.00,"
                                + "\"currency\":\"USD\",\"valueDate\":\"2026-12-21\",\"remitterName\":\"Halverson Grocers\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("MATCHED"))
                .andExpect(jsonPath("$.matchedAccount.clientReference").value("IRL-0042"));
    }

    @Test
    void previewsAndExecutesSweeps() throws Exception {
        mvc.perform(post("/api/v1/sweep-rules").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"IT-R1\",\"clientId\":\"CUST-1099\",\"headerAccount\":\"4001002005\","
                                + "\"participantAccount\":\"4001002505\",\"type\":\"ZERO_BALANCE\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/sweeps/preview").param("clientId", "CUST-1099").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"4001002005\":1000.00,\"4001002505\":250.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].direction").value("CONCENTRATE"))
                .andExpect(jsonPath("$[0].amount").value(250.00));
        mvc.perform(post("/api/v1/sweeps/execute").param("clientId", "CUST-1099").param("businessDate", "2026-12-21"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].amount").value(74210.33));
    }

    @Test
    void uploadsAndSubmitsBulkFile() throws Exception {
        String date = LocalDate.now().plusDays(7).toString();
        String file = "payee_name,routing_number,account_number,amount,reference,execution_date\n"
                + "Lindqvist Irrigation Services,159300266,778812340,4200.00,INV-1184," + date + "\n"
                + "TRAILER,1,4200.00\n";
        String created = mvc.perform(post("/api/v1/bulk-payments").param("clientId", "CUST-1005")
                        .param("debtorAccount", "4001002005").contentType("text/csv").content(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");

        mvc.perform(post("/api/v1/bulk-payments/" + id + "/submission"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("SUBMITTED"));
        mvc.perform(get("/api/v1/bulk-payments/" + id + "/report"))
                .andExpect(status().isOk());
    }

    @Test
    void unknownBatchIs404() throws Exception {
        mvc.perform(get("/api/v1/bulk-payments/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}

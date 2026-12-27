package com.backend.elearning;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.web.servlet.MockMvc;

/** Reads the bell of an account through the API. */
record NotificationClient(MockMvc mockMvc) {

    static final String NOTIFICATIONS = "/api/v1/notifications";

    List<Map<String, Object>> list(UserDetails account) {
        try {
            String response = mockMvc.perform(get(NOTIFICATIONS).with(user(account)))
                    .andExpect(jsonPath("$.status").value("200"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            return JsonPath.read(response, "$.data.content");
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

    /** The data of every notification of one type, newest first. */
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> data(UserDetails account, String type) {
        return list(account).stream()
                .filter(notification -> type.equals(notification.get("type")))
                .map(notification -> (Map<String, Object>) notification.get("data"))
                .toList();
    }
}

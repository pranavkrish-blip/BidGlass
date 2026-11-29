package com.bidglass;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.security.oauth2.client.registration.google.redirect-uri=https://bidglass92.vercel.app/login/oauth2/code/google"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductionGoogleOAuthConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void authorizationRequestUsesTheVercelCallbackProxiedToRender() throws Exception {
        mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString(
                        "redirect_uri=https://bidglass92.vercel.app/login/oauth2/code/google")));
    }
}

package com.unpar.scheduler.config;

import com.unpar.scheduler.controller.AuthController;
import com.unpar.scheduler.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@Import({SecurityConfig.class, WebRoutingConfig.class})
class WebRoutingConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    @Test
    void rootAndLoginHtmlRedirectToPortalLogin() throws Exception {
        mockMvc.perform(get("/"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dosen/index.html"));

        mockMvc.perform(get("/login.html"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dosen/index.html"));
    }

    @Test
    void portalLoginPageLoadsSuccessfully() throws Exception {
        mockMvc.perform(get("/dosen/index.html"))
            .andExpect(status().isOk());
    }
}

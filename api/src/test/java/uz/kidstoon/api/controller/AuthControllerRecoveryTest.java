package uz.kidstoon.api.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.kidstoon.api.security.AuthCookieHelper;
import uz.kidstoon.api.security.CsrfOriginValidator;
import uz.kidstoon.api.service.AuthService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerRecoveryTest {

    private final AuthService authService = mock(AuthService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new AuthController(authService, mock(AuthCookieHelper.class), mock(CsrfOriginValidator.class))).build();

    @Test
    @DisplayName("forgot-password returns an identical response for registered and unknown emails")
    void forgotPasswordIsUniform() throws Exception {
        MvcResult a = mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"known@kidstoon.uz\"}")).andExpect(status().isOk()).andReturn();
        MvcResult b = mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unknown@kidstoon.uz\"}")).andExpect(status().isOk()).andReturn();
        assertThat(a.getResponse().getContentAsString()).isEqualTo(b.getResponse().getContentAsString());
    }
}

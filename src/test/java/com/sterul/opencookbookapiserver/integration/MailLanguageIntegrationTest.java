package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import jakarta.mail.internet.MimeMessage;

/**
 * The language of an account and of its mails, over real http.
 *
 * The unit tests either side of this one take the language as given. What is checked here is the
 * one thing they cannot be: that the header a client sends actually arrives, is written down, and
 * comes back out as the language of the mail - including on the endpoints nobody is signed in
 * for, which are all of the ones that send a mail to somebody who is not currently looking.
 */
@SpringBootTest(properties = {
        "opencookbook.smtp-host=smtp.cookpal.invalid",
        "opencookbook.instanceURL=https://cookpal.invalid",
        "opencookbook.mail-from=cookpal@cookpal.invalid"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class MailLanguageIntegrationTest extends IntegrationTestBase {

    private static final String GERMAN_BROWSER = "de-AT,de;q=0.9,en;q=0.5";
    private static final String ENGLISH_BROWSER = "en-GB,en;q=0.9";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    /** Mocked at the boundary, so that everything above it - templates included - really runs. */
    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setUpInstance() {
        TestInstance.setUp(userRepository);
    }

    @Test
    void aGermanBrowserSigningUpIsRememberedAndGetsAGermanMail() throws Exception {
        var address = signUp(GERMAN_BROWSER);

        assertEquals("de", userRepository.findByEmailAddress(address).getLanguage());
        assertEquals("Bestätige dein CookPal-Konto", subjectOfSentMail());
    }

    @Test
    void aClientThatSaysNothingIsNotWrittenDownAndGetsTheDefault() throws Exception {
        // "said nothing" has to stay distinguishable from "asked for English", or an account can
        // never follow a later change of default.
        var address = signUp(null);

        assertNull(userRepository.findByEmailAddress(address).getLanguage());
        assertEquals("Confirm your CookPal account", subjectOfSentMail());
    }

    @Test
    void signingInFromAPhoneInAnotherLanguageKeepsTheAccountsLanguage() throws Exception {
        var address = signUp(ENGLISH_BROWSER);
        activate(address);

        logIn(address, GERMAN_BROWSER, ApiLevel.newest().level());

        assertEquals("en", userRepository.findByEmailAddress(address).getLanguage());
    }

    @Test
    void signingInGivesAnAccountWithoutALanguageTheClients() throws Exception {
        var address = signUp(null);
        activate(address);

        logIn(address, GERMAN_BROWSER, ApiLevel.newest().level());

        assertEquals("de", userRepository.findByEmailAddress(address).getLanguage());
    }

    @Test
    void anAppWithoutTheLanguageSettingChangesItBySigningIn() throws Exception {
        var address = signUp(ENGLISH_BROWSER);
        activate(address);

        logIn(address, GERMAN_BROWSER, ApiLevel.L2);

        assertEquals("de", userRepository.findByEmailAddress(address).getLanguage());
    }

    @Test
    void renewingATokenFromAnAppWithoutTheLanguageSettingChangesIt() throws Exception {
        var address = signUp(ENGLISH_BROWSER);
        activate(address);
        var refreshToken = logIn(address, ENGLISH_BROWSER, ApiLevel.L2);

        renew(refreshToken, GERMAN_BROWSER, ApiLevel.L2);

        assertEquals("de", userRepository.findByEmailAddress(address).getLanguage());
    }

    @Test
    void renewingATokenKeepsTheAccountsLanguageAlsoForAnAppFromBeforeApiLevels() throws Exception {
        var address = signUp(ENGLISH_BROWSER);
        activate(address);
        var refreshToken = logIn(address, ENGLISH_BROWSER, ApiLevel.newest().level());

        refreshToken = renew(refreshToken, GERMAN_BROWSER, ApiLevel.newest().level());
        renew(refreshToken, GERMAN_BROWSER, null);

        assertEquals("en", userRepository.findByEmailAddress(address).getLanguage());
    }

    @Test
    void theLanguageChosenInTheAppIsTheAccountsAndItsMailsFollow() throws Exception {
        var address = signUp(GERMAN_BROWSER);

        mockMvc.perform(chooseLanguage(address, "fr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("fr"));
        mockMvc.perform(post("/api/v1/users/requestPasswordReset")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", GERMAN_BROWSER)
                .content("{\"emailAddress\":\"" + address + "\"}"))
                .andExpect(status().isOk());

        assertEquals("Réinitialise ton mot de passe CookPal", subjectOfSentMail());
    }

    @Test
    void aLanguageTheInstanceDoesNotHaveIsRefused() throws Exception {
        var address = signUp(GERMAN_BROWSER);

        mockMvc.perform(chooseLanguage(address, "xx")).andExpect(status().isBadRequest());

        assertEquals("de", userRepository.findByEmailAddress(address).getLanguage());
    }

    @Test
    void aPasswordResetIsWrittenInTheAccountsLanguageNotTheBrowsersAtTheLoginScreen() throws Exception {
        // Nobody is signed in for this one, and the browser asking is not necessarily the phone
        // the account is used from. The account is the better answer of the two.
        var address = signUp(GERMAN_BROWSER);

        mockMvc.perform(post("/api/v1/users/requestPasswordReset")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", ENGLISH_BROWSER)
                .content("{\"emailAddress\":\"" + address + "\"}"))
                .andExpect(status().isOk());

        assertEquals("Neues Passwort für CookPal", subjectOfSentMail());
    }

    @Test
    void aMailReallyLeavesWithBothPartsAndTheLogoInside() throws Exception {
        signUp(GERMAN_BROWSER);

        var raw = new ByteArrayOutputStream();
        lastSentMail().writeTo(raw);
        assertTrue(raw.toString().contains("multipart/alternative"), "there is no plain text alternative");
        assertTrue(raw.toString().contains("Content-ID: <cookpal-logo>"), "the logo did not travel with it");
    }

    private String signUp(String acceptLanguage) throws Exception {
        when(javaMailSender.createMimeMessage()).thenAnswer(call -> new JavaMailSenderImpl().createMimeMessage());

        var address = UUID.randomUUID() + "@cookpal.invalid";
        var request = post("/api/v1/users/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"emailAddress\":\"" + address + "\",\"password\":\"a-password\"}");
        if (acceptLanguage != null) {
            request = request.header("Accept-Language", acceptLanguage);
        }
        mockMvc.perform(request).andExpect(status().isOk());
        return address;
    }

    private void activate(String address) {
        var user = userRepository.findByEmailAddress(address);
        user.setActivated(true);
        userRepository.save(user);
    }

    private MockHttpServletRequestBuilder chooseLanguage(String address, String language) {
        return put("/api/v1/users/self/language")
                .with(user(address))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"language\":\"" + language + "\"}");
    }

    /** @return the refresh token */
    private String logIn(String address, String acceptLanguage, String apiLevel) throws Exception {
        return refreshTokenOf(post("/api/v1/users/login")
                .header(ApiLevel.HEADER, apiLevel)
                .content("{\"emailAddress\":\"" + address + "\",\"password\":\"a-password\"}"), acceptLanguage);
    }

    /** @param apiLevel null for an app from before API levels */
    private String renew(String refreshToken, String acceptLanguage, String apiLevel) throws Exception {
        var request = post("/api/v1/users/refreshToken").content("{\"refreshToken\":\"" + refreshToken + "\"}");
        if (apiLevel != null) {
            request.header(ApiLevel.HEADER, apiLevel);
        }
        return refreshTokenOf(request, acceptLanguage);
    }

    private String refreshTokenOf(MockHttpServletRequestBuilder request, String acceptLanguage) throws Exception {
        var response = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", acceptLanguage))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.refreshToken");
    }

    private String subjectOfSentMail() throws Exception {
        return lastSentMail().getSubject();
    }

    private MimeMessage lastSentMail() {
        var captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender, atLeastOnce()).send(captor.capture());
        return captor.getValue();
    }
}

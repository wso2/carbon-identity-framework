/*
 * Copyright (c) 2022-2026, WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.application.authentication.framework.handler.step.impl;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.http.client.utils.URIBuilder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.application.authentication.framework.ApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.AuthenticatorFlowStatus;
import org.wso2.carbon.identity.application.authentication.framework.LocalApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.config.ConfigurationFacade;
import org.wso2.carbon.identity.application.authentication.framework.config.model.AuthenticatorConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.SequenceConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.StepConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.graph.AuthenticationGraph;
import org.wso2.carbon.identity.application.authentication.framework.context.AuthenticationContext;
import org.wso2.carbon.identity.application.authentication.framework.exception.AuthenticationFailedException;
import org.wso2.carbon.identity.application.authentication.framework.exception.FrameworkException;
import org.wso2.carbon.identity.application.authentication.framework.exception.LogoutFailedException;
import org.wso2.carbon.identity.application.authentication.framework.internal.core.ApplicationAuthenticatorManager;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedIdPData;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedUser;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticationResult;
import org.wso2.carbon.identity.application.authentication.framework.model.CommonAuthResponseWrapper;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkUtils;
import org.wso2.carbon.identity.application.authentication.framwork.test.utils.CommonTestUtils;
import org.wso2.carbon.identity.application.common.model.IdentityProvider;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.identity.common.testng.WithCarbonHome;
import org.wso2.carbon.identity.core.ServiceURL;
import org.wso2.carbon.identity.core.ServiceURLBuilder;
import org.wso2.carbon.identity.core.URLBuilderException;
import org.wso2.carbon.identity.core.model.IdentityErrorMsgContext;
import org.wso2.carbon.identity.core.util.IdentityCoreConstants;
import org.wso2.carbon.identity.core.util.IdentityUtil;
import org.wso2.carbon.identity.flow.mgt.Constants;
import org.wso2.carbon.identity.flow.mgt.model.FlowConfigDTO;
import org.wso2.carbon.identity.flow.mgt.utils.FlowMgtConfigUtils;
import org.wso2.carbon.user.core.UserCoreConstants;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.MockitoAnnotations.initMocks;

/**
 * This test ensures that the retry page is returned when relevant properties are set with the values. The default
 * behavior is to return to the login page after login failure.
 */
@WithCarbonHome
public class DefaultStepHandlerTest {

    @Mock
    HttpServletRequest request;

    @Mock
    HttpServletResponse response;

    @Spy
    DefaultStepHandler defaultStepHandler;


    @BeforeMethod
    public void setUp() {

        initMocks(this);
    }

    @Test
    public void testGetInstance() {

        CommonTestUtils.testSingleton(
                DefaultStepHandler.getInstance(),
                DefaultStepHandler.getInstance()
        );
    }

    @DataProvider
    public Object[][] isRedirectionToRetryPageOnAccountLockData() {

        AuthenticationContext context1 = new AuthenticationContext();
        context1.setSendToMultiOptionPage(true);
        AuthenticationContext context2 = new AuthenticationContext();
        context2.setSendToMultiOptionPage(false);
        Map<String, String> parametersMap1 = new HashMap<>();
        parametersMap1.put(FrameworkConstants.SHOW_AUTH_FAILURE_REASON_ON_LOGIN_PAGE_CONF, "true");
        Map<String, String> parametersMap2 = new HashMap<>();
        parametersMap2.put(FrameworkConstants.REDIRECT_TO_RETRY_PAGE_ON_ACCOUNT_LOCK_CONF, "true");

        return new Object[][] {
                {context1, null, false},
                {context2, null, false},
                {context2, parametersMap1, false},
                {context2, parametersMap2, true}
        };
    }

    @Test(dataProvider = "isRedirectionToRetryPageOnAccountLockData")
    public void testIsRedirectionToRetryPageOnAccountLock(Object contextObj, Map<String, String> parameters,
                                                          boolean result) {

        AuthenticationContext context = (AuthenticationContext) contextObj;
        AuthenticatorConfig authenticatorConfig = spy(new AuthenticatorConfig());
        when(defaultStepHandler.getAuthenticatorConfig()).thenReturn(authenticatorConfig);
        when(defaultStepHandler.getAuthenticatorConfig().getParameterMap()).thenReturn(parameters);
        if (result) {
            Assert.assertTrue(defaultStepHandler.isRedirectionToRetryPageOnAccountLock(context));
        } else {
            Assert.assertFalse(defaultStepHandler.isRedirectionToRetryPageOnAccountLock(context));
        }
    }

    @DataProvider
    public Object[][] getRedirectUrlAsRetryPageData() {

        return new Object[][] {
                {true},
                {false}
        };
    }

    @Test(dataProvider = "getRedirectUrlAsRetryPageData")
    public void testGetRedirectUrlAsRetryPage(boolean redirectToRetryPageOnAccountLock)
            throws URISyntaxException, IOException {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class)) {
            // The authConfig "redirectToRetryPageOnAccountLock" has to be true to return the retry page as redirectUrl.
            Map<String, String> authParameters = new HashMap<>();
            authParameters.put(
                    FrameworkConstants.REDIRECT_TO_RETRY_PAGE_ON_ACCOUNT_LOCK_CONF,
                    String.valueOf(redirectToRetryPageOnAccountLock));
            AuthenticatorConfig authenticatorConfig = spy(new AuthenticatorConfig());
            when(defaultStepHandler.getAuthenticatorConfig()).thenReturn(authenticatorConfig);
            when(defaultStepHandler.getAuthenticatorConfig().getParameterMap()).thenReturn(authParameters);

            // Context needs to be passed as a parameter for the getRedirectUrl method.
            // "SendToMultipleOptionPage" property value should be false.
            AuthenticationContext context = spy(new AuthenticationContext());
            context.setSendToMultiOptionPage(false);

            // ErrorContext has to be null.
            // So errorContextParams will be filled with query parameters.
            // Then errorContextParams will be used to build errorParamString.
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(null);

            // RetryParam needs to be passed as a parameter for the getRedirectUrl method.
            // Not relevant to the test flow furthermore.
            String retryParam = "";
            doReturn(retryParam).when(defaultStepHandler).handleIdentifierFirstLogin(context, retryParam);

            // The authConfig "showAuthFailureReason" can't be null and should be true.
            String showAuthFailureReason = "true";
            String maskUserNotExistsErrorCode = "true";

            // AuthenticatorNames and loginPage needs to be passed as parameters for the getRedirectUrl method.
            // Not relevant to the test flow furthermore.
            String authenticatorNames = "";
            String loginPage = "";

            // The basicAuthRedirectUrl should contain the error code for the user locked state as query parameters
            URIBuilder basicAuthRedirectUrlBuilder = new URIBuilder("http://example.com/");
            basicAuthRedirectUrlBuilder.addParameter(
                    FrameworkConstants.ERROR_CODE,
                    UserCoreConstants.ErrorCode.USER_IS_LOCKED);
            String basicAuthRedirectUrl = basicAuthRedirectUrlBuilder.build().toString();
            response = spy(new CommonAuthResponseWrapper(response));
            when(((CommonAuthResponseWrapper) response).getRedirectURL()).thenReturn(basicAuthRedirectUrl);

            defaultStepHandler.getRedirectUrl(request, response, context, authenticatorNames,
                    showAuthFailureReason, retryParam, loginPage);

            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(response).encodeRedirectURL(captor.capture());
            if (redirectToRetryPageOnAccountLock) {
                Assert.assertTrue(captor.getValue().contains(
                        FrameworkConstants.DefaultUrlContexts.AUTHENTICATION_ENDPOINT_RETRY));
            } else {
                Assert.assertFalse(captor.getValue().contains(
                        FrameworkConstants.DefaultUrlContexts.AUTHENTICATION_ENDPOINT_RETRY));
            }
        }
    }

    @DataProvider
    public Object[] getOTPBasedFailedLoginScenarios() {

        return new Object[]{
                IdentityCoreConstants.ASK_PASSWORD_SET_PASSWORD_VIA_OTP_ERROR_CODE,
                IdentityCoreConstants.ADMIN_FORCED_USER_PASSWORD_RESET_VIA_OTP_ERROR_CODE
        };
    }

    @Test(dataProvider = "getOTPBasedFailedLoginScenarios")
    public void testGetRedirectURLWhenAuthenticationFail(String errorCode)
            throws URISyntaxException, IOException, URLBuilderException {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<ServiceURLBuilder> serviceURLBuilder = mockStatic(ServiceURLBuilder.class);
             MockedStatic<FlowMgtConfigUtils> flowMgtConfigUtil = mockStatic(FlowMgtConfigUtils.class)) {

            String callbackUrl = "http://localhost:8080/callback";

            AuthenticationContext context = new AuthenticationContext();
            context.setTenantDomain("carbon.super");
            IdentityErrorMsgContext errorMsgContext = mock(IdentityErrorMsgContext.class);
            when(errorMsgContext.getErrorCode()).thenReturn(errorCode);
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(errorMsgContext);

            // Mock ServiceURLBuilder chain
            ServiceURLBuilder mockServiceURLBuilder = mock(ServiceURLBuilder.class);
            ServiceURL mockServiceURL = mock(ServiceURL.class);
            serviceURLBuilder.when(ServiceURLBuilder::create).thenReturn(mockServiceURLBuilder);
            when(mockServiceURLBuilder.addPath(any(String.class))).thenReturn(mockServiceURLBuilder);
            when(mockServiceURLBuilder.build()).thenReturn(mockServiceURL);  // Deprecated method used in the code
            when(mockServiceURLBuilder.build(any(String.class))).thenReturn(mockServiceURL);  // Non-deprecated method
            when(mockServiceURL.getAbsolutePublicURL()).thenReturn(callbackUrl);

            FlowConfigDTO flowConfigDTO = new FlowConfigDTO();
            flowConfigDTO.setIsEnabled(true);
            flowMgtConfigUtil.when(() -> FlowMgtConfigUtils.getFlowConfig(
                    Constants.FlowTypes.INVITED_USER_REGISTRATION.getType(), "carbon.super"))
                    .thenReturn(flowConfigDTO);
            // RetryParam needs to be passed as a parameter for the getRedirectUrl method.
            // Not relevant to the test flow furthermore.
            String retryParam = "";
            doReturn(retryParam).when(defaultStepHandler).handleIdentifierFirstLogin(context, retryParam);

            // The basicAuthRedirectUrl should contain the error code for the user locked state as query parameters
            URIBuilder basicAuthRedirectUrlBuilder = new URIBuilder("http://example.com/");
            basicAuthRedirectUrlBuilder.addParameter(
                    FrameworkConstants.ERROR_CODE,
                    UserCoreConstants.ErrorCode.USER_IS_LOCKED);
            String basicAuthRedirectUrl = basicAuthRedirectUrlBuilder.build().toString();
            response = spy(new CommonAuthResponseWrapper(response));
            when(((CommonAuthResponseWrapper) response).getRedirectURL()).thenReturn(basicAuthRedirectUrl);

            String redirectUrl = defaultStepHandler.getRedirectUrl(request, response, context, "",
                    "true", retryParam, "");
            Assert.assertTrue(redirectUrl.contains(URLEncoder.encode(callbackUrl, "UTF-8")));

            when(request.getParameter("username")).thenReturn("testUser");
            redirectUrl = defaultStepHandler.getRedirectUrl(request, response, context, "",
                    "false", retryParam, "");
            Assert.assertTrue(redirectUrl.contains(URLEncoder.encode(callbackUrl, "UTF-8")));
        }
    }

    /**
     * Data provider for testLoginFailureNotLoggedForDefinedRecoveryScenarios.
     *
     * @return Object[][] with error codes.
     */
    @DataProvider
    public Object[][] emailVerificationErrorCodes() {

        return new Object[][] {
                { IdentityCoreConstants.USER_EMAIL_NOT_VERIFIED_ERROR_CODE, "email.verification.pending" },
                { IdentityCoreConstants.USER_EMAIL_OTP_NOT_VERIFIED_ERROR_CODE, "email.otp.verification.pending" }
        };
    }

    @Test(dataProvider = "emailVerificationErrorCodes")
    public void testGetRedirectURLWhenEmailOTPVerificationAuthenticationFail(String errorCode, String failureMessage)
            throws URISyntaxException, IOException {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class)) {

            AuthenticationContext context = new AuthenticationContext();
            IdentityErrorMsgContext errorMsgContext = mock(IdentityErrorMsgContext.class);
            when(errorMsgContext.getErrorCode()).thenReturn(errorCode);
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(errorMsgContext);

            // RetryParam needs to be passed as a parameter for the getRedirectUrl method.
            // Not relevant to the test flow furthermore.
            String retryParam = "";
            doReturn(retryParam).when(defaultStepHandler).handleIdentifierFirstLogin(context, retryParam);

            // The basicAuthRedirectUrl should contain the error code for the user locked state as query parameters
            URIBuilder basicAuthRedirectUrlBuilder = new URIBuilder("http://example.com/");
            basicAuthRedirectUrlBuilder.addParameter(
                    FrameworkConstants.ERROR_CODE,
                    UserCoreConstants.ErrorCode.USER_IS_LOCKED);
            String basicAuthRedirectUrl = basicAuthRedirectUrlBuilder.build().toString();
            response = spy(new CommonAuthResponseWrapper(response));
            when(((CommonAuthResponseWrapper) response).getRedirectURL()).thenReturn(basicAuthRedirectUrl);

            String redirectUrl = defaultStepHandler.getRedirectUrl(request, response, context, "",
                    "true", retryParam, "");
            Assert.assertTrue(redirectUrl.contains(errorCode));
            Assert.assertTrue(redirectUrl.contains("authFailureMsg=" + failureMessage));
        }
    }

    /**
     * Data provider for testLoginFailureNotLoggedForDefinedRecoveryScenarios.
     *
     * @return Object[][] with error codes.
     */
    @DataProvider
    public Object[][] recoveryErrorCodeProvider() {

        return new Object[][] {
                { IdentityCoreConstants.ASK_PASSWORD_SET_PASSWORD_VIA_OTP_ERROR_CODE },
                { IdentityCoreConstants.USER_EMAIL_OTP_NOT_VERIFIED_ERROR_CODE }
        };
    }

    @Test(dataProvider = "recoveryErrorCodeProvider")
    public void testLoginFailureNotLoggedForDefinedRecoveryScenarios(String errorCode) throws FrameworkException,
            AuthenticationFailedException, LogoutFailedException {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<LoggerUtils> loggerUtils = mockStatic(LoggerUtils.class);
             MockedStatic<LogFactory> logFactory = mockStatic(LogFactory.class)) {

            // Mock the LOG instance.
            Log mockLog = mock(Log.class);
            when(mockLog.isDebugEnabled()).thenReturn(true);
            when(mockLog.isErrorEnabled()).thenReturn(true);
            logFactory.when(() -> LogFactory.getLog(DefaultStepHandler.class)).thenReturn(mockLog);

            AuthenticationContext context = mock(AuthenticationContext.class);
            SequenceConfig sequenceConfig = mock(SequenceConfig.class);
            when(context.getCurrentStep()).thenReturn(1);
            when(context.getSequenceConfig()).thenReturn(sequenceConfig);
            StepConfig stepConfig = mock(StepConfig.class);
            Map<Integer, StepConfig> stepMap = new HashMap<>();
            stepMap.put(1, stepConfig);
            when(sequenceConfig.getStepMap()).thenReturn(stepMap);

            IdentityErrorMsgContext errorMsgContext = mock(IdentityErrorMsgContext.class);
            when(errorMsgContext.getErrorCode()).thenReturn(errorCode);
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(errorMsgContext);

            // RetryParam needs to be passed as a parameter for the getRedirectUrl method.
            // Not relevant to the test flow furthermore.
            String retryParam = "";
            doReturn(retryParam).when(defaultStepHandler).handleIdentifierFirstLogin(context, retryParam);

            AuthenticatorConfig authenticatorConfig = mock(AuthenticatorConfig.class);
            ApplicationAuthenticator applicationAuthenticator = mock(ApplicationAuthenticator.class);
            when(authenticatorConfig.getApplicationAuthenticator()).thenReturn(applicationAuthenticator);
            when(applicationAuthenticator.isAuthenticationRequired(request, response, context)).thenReturn(true);
            when(applicationAuthenticator.process(request, response, context))
                    .thenThrow(new AuthenticationFailedException(errorCode));
            loggerUtils.when(LoggerUtils::isDiagnosticLogsEnabled).thenReturn(false);

            defaultStepHandler.doAuthentication(request, response, context, authenticatorConfig);

            verify(mockLog, never()).error("Authentication failed exception! " + errorCode);
        }
    }

    @Test(expectedExceptions = FrameworkException.class,
            expectedExceptionsMessageRegExp = "Invalid user assertion.")
    public void testHandleResponseNoneCanHandle() throws Exception {

        // Arrange
        DefaultStepHandler handler = spy(DefaultStepHandler.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        AuthenticationContext context = mock(AuthenticationContext.class);
        SequenceConfig sequenceConfig = mock(SequenceConfig.class);
        StepConfig stepConfig = mock(StepConfig.class);
        AuthenticatorConfig authenticatorConfig = mock(AuthenticatorConfig.class);
        ApplicationAuthenticator authenticator = mock(ApplicationAuthenticator.class);

        Map<Integer, StepConfig> stepMap = new HashMap<>();
        stepMap.put(1, stepConfig);
        List<AuthenticatorConfig> authenticatorList = Collections.singletonList(authenticatorConfig);

        when(context.getSequenceConfig()).thenReturn(sequenceConfig);
        when(context.getCurrentStep()).thenReturn(1);
        when(sequenceConfig.getStepMap()).thenReturn(stepMap);
        when(stepConfig.getAuthenticatorList()).thenReturn(authenticatorList);
        when(authenticatorConfig.getApplicationAuthenticator()).thenReturn(authenticator);
        when(authenticator.canHandleRequestFromMultiOptionStep(request, context)).thenReturn(false);
        when(authenticator.canHandleWithUserAssertion(request, response, context)).thenReturn(false);
        when(authenticator.getName()).thenReturn("TestAuthenticator");

        try (MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {
            frameworkUtils.when(() ->
                    FrameworkUtils.contextHasUserAssertion(any(), any())
            ).thenReturn(true);
            // Should throw FrameworkException
            handler.handleResponse(request, response, context);
        }
    }

    @DataProvider
    public Object[][] accountLockBaseUrlProvider() {
        return new Object[][]{
                {true, "/authenticationendpoint/login.do",
                        "/authenticationendpoint/retry.do", "/authenticationendpoint/retry.do"},
                {false, "/authenticationendpoint/login.do",
                        "/authenticationendpoint/retry.do", "/authenticationendpoint/login.do"}
        };
    }
    @Test(dataProvider = "accountLockBaseUrlProvider")
    public void testAccountLockBaseUrlSelection(boolean isRetryEnabled, String loginPage,
                                                String configRetryUrl, String expectedBaseUrl)
            throws URISyntaxException, IOException {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<ConfigurationFacade> configurationFacade = mockStatic(ConfigurationFacade.class)) {

            ConfigurationFacade mockConfigInstance = mock(ConfigurationFacade.class);
            configurationFacade.when(ConfigurationFacade::getInstance).thenReturn(mockConfigInstance);
            when(mockConfigInstance.getAuthenticationEndpointRetryURL()).thenReturn(configRetryUrl);

            AuthenticationContext context = spy(new AuthenticationContext());
            context.setSendToMultiOptionPage(false);

            Map<String, String> authParameters = new HashMap<>();
            authParameters.put(
                    FrameworkConstants.REDIRECT_TO_RETRY_PAGE_ON_ACCOUNT_LOCK_CONF,
                    String.valueOf(isRetryEnabled));

            AuthenticatorConfig authenticatorConfig = spy(new AuthenticatorConfig());
            when(defaultStepHandler.getAuthenticatorConfig()).thenReturn(authenticatorConfig);
            when(defaultStepHandler.getAuthenticatorConfig().getParameterMap()).thenReturn(authParameters);

            IdentityErrorMsgContext errorMsgContext = mock(IdentityErrorMsgContext.class);
            when(errorMsgContext.getErrorCode()).thenReturn(UserCoreConstants.ErrorCode.USER_IS_LOCKED);
            when(errorMsgContext.getMaximumLoginAttempts()).thenReturn(5);
            when(errorMsgContext.getFailedLoginAttempts()).thenReturn(5);
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(errorMsgContext);

            URIBuilder basicAuthRedirectUrlBuilder =
                    new URIBuilder("https://localhost:9443/authenticationendpoint/login.do");
            basicAuthRedirectUrlBuilder
                    .addParameter(FrameworkConstants.ERROR_CODE, UserCoreConstants.ErrorCode.USER_IS_LOCKED);
            String basicAuthRedirectUrl = basicAuthRedirectUrlBuilder.build().toString();
            response = spy(new CommonAuthResponseWrapper(response));
            when(((CommonAuthResponseWrapper) response).getRedirectURL()).thenReturn(basicAuthRedirectUrl);

            String retryParam = "";
            doReturn(retryParam).when(defaultStepHandler).handleIdentifierFirstLogin(context, retryParam);
            String authenticatorNames = "BasicAuthenticator";
            String showAuthFailureReason = "true"; // Must be true to enter the logic block

            defaultStepHandler.getRedirectUrl(request, response, context, authenticatorNames,
                    showAuthFailureReason, retryParam, loginPage);

            ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
            verify(response).encodeRedirectURL(urlCaptor.capture());

            String actualUrl = urlCaptor.getValue();

            Assert.assertTrue(actualUrl.startsWith(expectedBaseUrl),
                    "Expected URL to start with " + expectedBaseUrl + " but found " + actualUrl);
        }
    }

    /**
     * Test that the authenticated user is properly set in the context subject when step is skipped in SSO.
     */
    @Test
    public void testSSOStepSkippingSetsContextSubject() throws FrameworkException {

        String testUsername = "ssoTestUser";

        try (MockedStatic<LoggerUtils> loggerUtils = mockStatic(LoggerUtils.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {

            loggerUtils.when(LoggerUtils::isDiagnosticLogsEnabled).thenReturn(false);

            // Authentication Context Setup.
            AuthenticationContext context = new AuthenticationContext();
            context.initializeAnalyticsData();
            context.setTenantDomain("carbon.super");
            context.setCurrentStep(1);

            // Authenticator Config Setup.
            AuthenticatorConfig authConfig = new AuthenticatorConfig();
            authConfig.setName("BasicAuthenticator");
            authConfig.setIdPNames(Collections.singletonList(FrameworkConstants.LOCAL_IDP_NAME));
            LocalApplicationAuthenticator authenticator = mock(LocalApplicationAuthenticator.class);
            when(authenticator.getName()).thenReturn("BasicAuthenticator");
            when(authenticator.getAuthMechanism()).thenReturn("basic");
            authConfig.setApplicationAuthenticator(authenticator);

            StepConfig stepConfig = new StepConfig();
            stepConfig.setOrder(1);
            stepConfig.setAuthenticatorList(Collections.singletonList(authConfig));
            SequenceConfig sequenceConfig = new SequenceConfig();
            sequenceConfig.setStepMap(Collections.singletonMap(1, stepConfig));
            context.setSequenceConfig(sequenceConfig);

            AuthenticatedUser user = new AuthenticatedUser();
            user.setUserName(testUsername);
            user.setTenantDomain("carbon.super");
            user.setUserStoreDomain("PRIMARY");

            AuthenticatedIdPData idPData = new AuthenticatedIdPData();
            idPData.setIdpName(FrameworkConstants.LOCAL_IDP_NAME);
            idPData.setUser(user);
            idPData.addAuthenticator(authConfig);

            Map<String, AuthenticatedIdPData> authenticatedIdPs = new HashMap<>();
            authenticatedIdPs.put(FrameworkConstants.LOCAL_IDP_NAME, idPData);
            context.setPreviousAuthenticatedIdPs(authenticatedIdPs);
            context.setCurrentAuthenticatedIdPs(new HashMap<>());

            // Mock FrameworkUtils.
            frameworkUtils.when(() -> FrameworkUtils.getAuthenticatedStepIdPs(any(StepConfig.class), any(Map.class)))
                    .thenReturn(Collections.singletonMap(FrameworkConstants.LOCAL_IDP_NAME, authConfig));
            frameworkUtils.when(() -> FrameworkUtils.getAuthenticatorIdPMappingString(anyList()))
                    .thenReturn("BasicAuthenticator:LOCAL");

            defaultStepHandler.handle(request, response, context);

            Assert.assertNotNull(context.getSubject(),
                    "Context subject should be set when step is skipped in SSO.");
            Assert.assertEquals(context.getSubject().getUserName(), testUsername,
                    "Subject username should match the authenticated user.");
            Assert.assertEquals(context.getSubject().getTenantDomain(), "carbon.super",
                    "Subject tenant domain should match the authenticated user.");
        }
    }

    /**
     * Test that a step completed through the userAbort request parameter does not leave the request authenticated.
     */
    @Test
    public void testUserAbortMarksRequestAsNotAuthenticated() throws Exception {

        try (MockedStatic<LoggerUtils> loggerUtils = mockStatic(LoggerUtils.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {

            loggerUtils.when(LoggerUtils::isDiagnosticLogsEnabled).thenReturn(false);

            AuthenticationContext context = new AuthenticationContext();
            context.initializeAnalyticsData();
            context.setTenantDomain("carbon.super");
            context.setCurrentStep(2);

            AuthenticatorConfig authConfig = new AuthenticatorConfig();
            authConfig.setName("EmailOTP");
            authConfig.setIdPNames(Collections.singletonList(FrameworkConstants.LOCAL_IDP_NAME));
            LocalApplicationAuthenticator authenticator = mock(LocalApplicationAuthenticator.class);
            when(authenticator.getName()).thenReturn("EmailOTP");
            authConfig.setApplicationAuthenticator(authenticator);

            StepConfig stepConfig = new StepConfig();
            stepConfig.setOrder(2);
            stepConfig.setAuthenticatorList(Collections.singletonList(authConfig));
            SequenceConfig sequenceConfig = new SequenceConfig();
            sequenceConfig.setStepMap(Collections.singletonMap(2, stepConfig));
            context.setSequenceConfig(sequenceConfig);
            context.setCurrentAuthenticatedIdPs(new HashMap<>());

            frameworkUtils.when(() -> FrameworkUtils.getAuthenticatedStepIdPs(any(StepConfig.class), any(Map.class)))
                    .thenReturn(Collections.emptyMap());
            when(request.getParameter(FrameworkConstants.RequestParams.USER_ABORT)).thenReturn("true");

            defaultStepHandler.handle(request, response, context);

            Assert.assertTrue(stepConfig.isCompleted(), "Step should be marked as completed on user abort.");
            Assert.assertFalse(context.isRequestAuthenticated(),
                    "Request should not be authenticated when the step is completed through user abort.");
            verify(request).setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS,
                    AuthenticatorFlowStatus.USER_ABORT);
            verify(authenticator, never()).process(any(HttpServletRequest.class), any(HttpServletResponse.class),
                    any(AuthenticationContext.class));
        }
    }

    @Test
    public void testAPIBasedFlowWithUnsupportedAuthenticatorSetsErrorProperties() throws Exception {

        try (MockedStatic<LoggerUtils> loggerUtils = mockStatic(LoggerUtils.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {

            HttpServletRequest request = mock(HttpServletRequest.class);
            HttpServletResponse response = mock(HttpServletResponse.class);
            AuthenticationContext context = mock(AuthenticationContext.class);
            SequenceConfig sequenceConfig = mock(SequenceConfig.class);
            StepConfig stepConfig = mock(StepConfig.class);
            AuthenticatorConfig authenticatorConfig = mock(AuthenticatorConfig.class);
            ApplicationAuthenticator authenticator = mock(ApplicationAuthenticator.class);

            when(context.getSequenceConfig()).thenReturn(sequenceConfig);
            when(context.getCurrentStep()).thenReturn(1);
            Map<Integer, StepConfig> stepMap = new HashMap<>();
            stepMap.put(1, stepConfig);
            when(sequenceConfig.getStepMap()).thenReturn(stepMap);
            when(stepConfig.getOrder()).thenReturn(1);
            when(authenticatorConfig.getApplicationAuthenticator()).thenReturn(authenticator);
            when(authenticator.getName()).thenReturn("UnsupportedAuthenticator");
            when(authenticator.getFriendlyName()).thenReturn("Unsupported Authenticator");
            when(authenticator.isAPIBasedAuthenticationSupported()).thenReturn(false);
            when(context.getProperty(FrameworkConstants.AUTH_ERROR_CODE))
                    .thenReturn(FrameworkConstants.ERROR_STATUS_AUTHENTICATOR_NOT_SUPPORTED);
            frameworkUtils.when(() -> FrameworkUtils.isAPIBasedAuthenticationFlow(request)).thenReturn(true);
            loggerUtils.when(LoggerUtils::isDiagnosticLogsEnabled).thenReturn(false);
            defaultStepHandler.doAuthentication(request, response, context, authenticatorConfig);
            verify(context).setProperty(FrameworkConstants.AUTH_ERROR_CODE,
                    FrameworkConstants.ERROR_STATUS_AUTHENTICATOR_NOT_SUPPORTED);
        }
    }

    @Test
    public void testUnsupportedAuthenticatorSetsAuthResultAttributes() throws Exception {

        try (MockedStatic<LoggerUtils> loggerUtils = mockStatic(LoggerUtils.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {

            HttpServletRequest request = mock(HttpServletRequest.class);
            HttpServletResponse response = mock(HttpServletResponse.class);
            AuthenticationContext context = mock(AuthenticationContext.class);
            SequenceConfig sequenceConfig = mock(SequenceConfig.class);
            StepConfig stepConfig = mock(StepConfig.class);
            AuthenticatorConfig authenticatorConfig = mock(AuthenticatorConfig.class);
            ApplicationAuthenticator authenticator = mock(ApplicationAuthenticator.class);

            when(context.getSequenceConfig()).thenReturn(sequenceConfig);
            when(context.getCurrentStep()).thenReturn(1);
            when(context.getProperty(FrameworkConstants.AUTH_ERROR_CODE))
                    .thenReturn(FrameworkConstants.ERROR_STATUS_AUTHENTICATOR_NOT_SUPPORTED);
            Map<Integer, StepConfig> stepMap = new HashMap<>();
            stepMap.put(1, stepConfig);
            when(sequenceConfig.getStepMap()).thenReturn(stepMap);
            when(stepConfig.getOrder()).thenReturn(1);
            when(authenticatorConfig.getApplicationAuthenticator()).thenReturn(authenticator);
            when(authenticator.getName()).thenReturn("TestAuth");
            when(authenticator.getFriendlyName()).thenReturn("Test Authenticator");
            when(authenticator.isAPIBasedAuthenticationSupported()).thenReturn(false);
            frameworkUtils.when(() -> FrameworkUtils.isAPIBasedAuthenticationFlow(request)).thenReturn(true);
            loggerUtils.when(LoggerUtils::isDiagnosticLogsEnabled).thenReturn(false);
            defaultStepHandler.doAuthentication(request, response, context, authenticatorConfig);

            ArgumentCaptor<Boolean> flowConcludedCaptor = ArgumentCaptor.forClass(Boolean.class);
            verify(request).setAttribute(
                    org.mockito.ArgumentMatchers.eq(FrameworkConstants.IS_AUTH_FLOW_CONCLUDED),
                    flowConcludedCaptor.capture());
            Assert.assertTrue(flowConcludedCaptor.getValue(),
                    "Expected IS_AUTH_FLOW_CONCLUDED to be true");
            ArgumentCaptor<AuthenticationResult> authResultCaptor =
                    ArgumentCaptor.forClass(AuthenticationResult.class);
            verify(request).setAttribute(
                    org.mockito.ArgumentMatchers.eq(FrameworkConstants.RequestAttribute.AUTH_RESULT),
                    authResultCaptor.capture());

            AuthenticationResult authResult = authResultCaptor.getValue();
            Assert.assertFalse(authResult.isAuthenticated(),
                    "Expected authentication result to be not authenticated");
            Assert.assertEquals(authResult.getProperty(FrameworkConstants.AUTH_ERROR_CODE),
                    FrameworkConstants.ERROR_STATUS_AUTHENTICATOR_NOT_SUPPORTED);
        }
    }

    @DataProvider(name = "updateRetryParamForAPIBasedAuthFlowsData")
    public Object[][] updateRetryParamForAPIBasedAuthFlowsData() {

        // isAPIBased, includeFailureReason, retryParam, expectUserAccountLocked
        return new Object[][] {
                // API-based + flag enabled + no auth failure params → adds authFailure=true and authFailureMsg
                {true, "true", "", true},
                // API-based + flag enabled + authFailure=true present + no authFailureMsg → appends authFailureMsg
                {true, "true", "&authFailure=true", true},
                // API-based + flag enabled + authFailureMsg already exists → replaces with user.account.locked
                {true, "true", "&authFailure=true&authFailureMsg=other.message", true},
                // Not API-based flow → retryParam unchanged, no user.account.locked added
                {false, "true", "", false},
                // Flag disabled → retryParam unchanged, no user.account.locked added
                {true, "false", "", false},
        };
    }

    @Test(dataProvider = "updateRetryParamForAPIBasedAuthFlowsData")
    public void testUpdateRetryParamForAPIBasedAuthFlows(boolean isAPIBased, String includeFailureReason,
                                                         String retryParam, boolean expectUserAccountLocked)
            throws URISyntaxException, IOException {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {

            IdentityErrorMsgContext errorMsgContext = mock(IdentityErrorMsgContext.class);
            when(errorMsgContext.getErrorCode()).thenReturn(UserCoreConstants.ErrorCode.USER_IS_LOCKED);
            when(errorMsgContext.getMaximumLoginAttempts()).thenReturn(5);
            when(errorMsgContext.getFailedLoginAttempts()).thenReturn(3);
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(errorMsgContext);
            identityUtil.when(() -> IdentityUtil.getProperty(
                    FrameworkConstants.INCLUDE_AUTH_FAILURE_REASON_IN_API_BASED_AUTH_RESPONSE))
                    .thenReturn(includeFailureReason);
            frameworkUtils.when(() -> FrameworkUtils.isAPIBasedAuthenticationFlow(request)).thenReturn(isAPIBased);

            AuthenticationContext context = new AuthenticationContext();
            doReturn(retryParam).when(defaultStepHandler).handleIdentifierFirstLogin(context, retryParam);

            AuthenticatorConfig authenticatorConfig = spy(new AuthenticatorConfig());
            when(defaultStepHandler.getAuthenticatorConfig()).thenReturn(authenticatorConfig);
            when(authenticatorConfig.getParameterMap()).thenReturn(new HashMap<>());

            response = spy(new CommonAuthResponseWrapper(response));
            when(((CommonAuthResponseWrapper) response).getRedirectURL()).thenReturn("http://example.com/");

            String redirectUrl = defaultStepHandler.getRedirectUrl(request, response, context, "",
                    "true", retryParam, "");

            if (expectUserAccountLocked) {
                Assert.assertTrue(redirectUrl.contains("authFailureMsg=user.account.locked"),
                        "Expected URL to contain authFailureMsg=user.account.locked but got: " + redirectUrl);
            } else {
                Assert.assertFalse(redirectUrl.contains("user.account.locked"),
                        "Expected URL not to contain user.account.locked but got: " + redirectUrl);
            }
        }
    }

    @Test
    public void testOrgDiscoveryParamsRouteToOrgIdentifierHandler() throws Exception {

        try (MockedStatic<LoggerUtils> loggerUtils = mockStatic(LoggerUtils.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class);
             MockedStatic<ConfigurationFacade> configFacadeMock = mockStatic(ConfigurationFacade.class)) {

            loggerUtils.when(LoggerUtils::isDiagnosticLogsEnabled).thenReturn(false);

            ConfigurationFacade configFacade = mock(ConfigurationFacade.class);
            configFacadeMock.when(ConfigurationFacade::getInstance).thenReturn(configFacade);
            when(configFacade.getAuthenticationEndpointURL()).thenReturn("/authenticationendpoint/login.do");

            HttpServletRequest mockRequest = mock(HttpServletRequest.class);
            HttpServletResponse mockResponse = mock(HttpServletResponse.class);
            when(mockRequest.getParameter(FrameworkConstants.OrgDiscoveryInputParameters.ORG_ID))
                    .thenReturn("org123");

            ApplicationAuthenticator orgAuthenticator = mock(ApplicationAuthenticator.class);
            when(orgAuthenticator.getName()).thenReturn(FrameworkConstants.ORGANIZATION_IDENTIFIER_HANDLER);
            when(orgAuthenticator.isAuthenticationRequired(any(), any(), any())).thenReturn(true);
            when(orgAuthenticator.process(any(), any(), any()))
                    .thenReturn(AuthenticatorFlowStatus.INCOMPLETE);

            AuthenticatorConfig authConfig = mock(AuthenticatorConfig.class);
            when(authConfig.getApplicationAuthenticator()).thenReturn(orgAuthenticator);

            StepConfig stepConfig = mock(StepConfig.class);
            when(stepConfig.getOrder()).thenReturn(1);
            when(stepConfig.getAuthenticatorList()).thenReturn(Collections.singletonList(authConfig));

            SequenceConfig sequenceConfig = mock(SequenceConfig.class);
            when(sequenceConfig.getStepMap()).thenReturn(Collections.singletonMap(1, stepConfig));

            AuthenticationContext authContext = mock(AuthenticationContext.class);
            when(authContext.getCurrentStep()).thenReturn(1);
            when(authContext.getSequenceConfig()).thenReturn(sequenceConfig);
            when(authContext.getCurrentAuthenticatedIdPs()).thenReturn(new HashMap<>());
            when(authContext.isPassiveAuthenticate()).thenReturn(false);
            when(authContext.isSharedAppLogin()).thenReturn(false);

            frameworkUtils.when(() -> FrameworkUtils.getApplicationName(authContext))
                    .thenReturn(Optional.empty());
            frameworkUtils.when(() -> FrameworkUtils.getAuthenticatorIdPMappingString(anyList()))
                    .thenReturn("");
            frameworkUtils.when(() -> FrameworkUtils.getAuthenticatedStepIdPs(
                    any(StepConfig.class), any(Map.class))).thenReturn(new HashMap<>());
            frameworkUtils.when(() -> FrameworkUtils.isAPIBasedAuthenticationFlow(mockRequest))
                    .thenReturn(false);
            frameworkUtils.when(() -> FrameworkUtils.getAuthenticatorPropertyMapFromIdP(any(), any()))
                    .thenReturn(new HashMap<>());

            defaultStepHandler.handle(mockRequest, mockResponse, authContext);

            verify(orgAuthenticator).process(mockRequest, mockResponse, authContext);
        }
    }

    private Method getHandleAuthInitDataOnRetryMethod() throws NoSuchMethodException {

        Method method = DefaultStepHandler.class.getDeclaredMethod("handleAuthInitDataOnRetryForAPIBasedFlow",
                HttpServletRequest.class, HttpServletResponse.class, AuthenticationContext.class);
        method.setAccessible(true);
        return method;
    }

    @Test
    public void testHandleAuthInitDataOnRetryForAPIBasedFlowPopulatesData() throws Exception {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<FrameworkUtils> frameworkUtils = mockStatic(FrameworkUtils.class)) {

            identityUtil.when(() -> IdentityUtil.getProperty(
                    FrameworkConstants.INCLUDE_AUTH_INIT_DATA_ON_RETRY_IN_API_BASED_AUTH_RESPONSE))
                    .thenReturn("true");
            IdentityErrorMsgContext errorMsgContext = mock(IdentityErrorMsgContext.class);
            identityUtil.when(IdentityUtil::getIdentityErrorMsg).thenReturn(errorMsgContext);
            frameworkUtils.when(() -> FrameworkUtils.isAPIBasedAuthenticationFlow(request)).thenReturn(true);

            String basicAuthName = "BasicAuthenticator";
            AuthenticationContext context = mock(AuthenticationContext.class);
            when(context.isSendToMultiOptionPage()).thenReturn(true);
            when(context.getProperty("multiOptionBasicAuthenticator")).thenReturn(basicAuthName);
            when(context.getCurrentStep()).thenReturn(1);

            SequenceConfig sequenceConfig = mock(SequenceConfig.class);
            when(context.getSequenceConfig()).thenReturn(sequenceConfig);
            StepConfig stepConfig = mock(StepConfig.class);
            when(sequenceConfig.getStepMap()).thenReturn(Collections.singletonMap(1, stepConfig));

            LocalApplicationAuthenticator basicAuthenticator = mock(LocalApplicationAuthenticator.class);
            when(basicAuthenticator.getAuthMechanism()).thenReturn("basic");
            when(basicAuthenticator.isAPIBasedAuthenticationSupported()).thenReturn(true);
            when(basicAuthenticator.getAuthInitiationData(context)).thenReturn(Optional.empty());
            when(basicAuthenticator.process(request, response, context))
                    .thenReturn(AuthenticatorFlowStatus.INCOMPLETE);

            AuthenticatorConfig basicAuthConfig = mock(AuthenticatorConfig.class);
            when(basicAuthConfig.getName()).thenReturn(basicAuthName);
            when(basicAuthConfig.getApplicationAuthenticator()).thenReturn(basicAuthenticator);
            when(stepConfig.getAuthenticatorList()).thenReturn(Collections.singletonList(basicAuthConfig));

            getHandleAuthInitDataOnRetryMethod().invoke(defaultStepHandler, request, response, context);

            // The resolved basic authenticator should be re-processed to populate the auth initiation data.
            verify(basicAuthenticator).process(request, response, context);
            // The context should be marked as retrying so downstream failure handling treats this as a retry.
            verify(context).setRetrying(true);
        }
    }

    @Test
    public void testHandleAuthInitDataOnRetryForAPIBasedFlowSkippedWhenConfigDisabled() throws Exception {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class)) {

            identityUtil.when(() -> IdentityUtil.getProperty(
                    FrameworkConstants.INCLUDE_AUTH_INIT_DATA_ON_RETRY_IN_API_BASED_AUTH_RESPONSE))
                    .thenReturn("false");
            AuthenticationContext context = mock(AuthenticationContext.class);

            getHandleAuthInitDataOnRetryMethod().invoke(defaultStepHandler, request, response, context);

            // When the config is disabled the method must return before touching the context.
            verify(context, never()).isSendToMultiOptionPage();
            verify(context, never()).setRetrying(anyBoolean());
        }
    }

    private static final String STEP_AUTHENTICATOR = "email-otp-authenticator";
    private static final String CONFIGURED_AUTHENTICATOR = "totp";

    /**
     * Build a context whose step 2 is narrowed to {@value #STEP_AUTHENTICATOR} while the application configured
     * both {@value #STEP_AUTHENTICATOR} and {@value #CONFIGURED_AUTHENTICATOR} for it.
     *
     * @param allOptionsSelectable Value of the step's allAuthenticationOptionsSelectable flag.
     * @param withGraph            Whether the application has an authentication script.
     * @return The authentication context.
     */
    private AuthenticationContext buildNarrowedStepContext(boolean allOptionsSelectable, boolean withGraph) {

        StepConfig liveStep = new StepConfig();
        liveStep.setOrder(2);
        liveStep.setAllAuthenticationOptionsSelectable(allOptionsSelectable);
        liveStep.setAuthenticatorList(new ArrayList<>(Collections.singletonList(
                new AuthenticatorConfig(STEP_AUTHENTICATOR, true, new HashMap<>()))));

        SequenceConfig sequenceConfig = new SequenceConfig();
        Map<Integer, StepConfig> liveStepMap = new HashMap<>();
        liveStepMap.put(2, liveStep);
        sequenceConfig.setStepMap(liveStepMap);

        if (withGraph) {
            StepConfig configuredStep = new StepConfig();
            configuredStep.setOrder(2);
            List<AuthenticatorConfig> configuredList = new ArrayList<>();
            configuredList.add(new AuthenticatorConfig(STEP_AUTHENTICATOR, true, new HashMap<>()));
            AuthenticatorConfig configuredTotp =
                    new AuthenticatorConfig(CONFIGURED_AUTHENTICATOR, true, new HashMap<>());
            configuredTotp.setApplicationAuthenticator(mock(ApplicationAuthenticator.class));
            configuredTotp.setIdPNames(new ArrayList<>(Collections.singletonList("LOCAL")));
            Map<String, IdentityProvider> idps = new HashMap<>();
            idps.put("LOCAL", new IdentityProvider());
            configuredTotp.setIdPs(idps);
            configuredList.add(configuredTotp);
            configuredStep.setAuthenticatorList(configuredList);

            AuthenticationGraph graph = new AuthenticationGraph();
            Map<Integer, StepConfig> configuredStepMap = new HashMap<>();
            configuredStepMap.put(2, configuredStep);
            graph.setStepMap(configuredStepMap);
            sequenceConfig.setAuthenticationGraph(graph);
        }

        AuthenticationContext context = new AuthenticationContext();
        context.setSequenceConfig(sequenceConfig);
        context.setCurrentStep(2);
        return context;
    }

    private StepConfig liveStepOf(AuthenticationContext context) {

        return context.getSequenceConfig().getStepMap().get(2);
    }

    private StepConfig configuredStepOf(AuthenticationContext context) {

        return context.getSequenceConfig().getAuthenticationGraph().getStepMap().get(2);
    }

    /**
     * Stub the authenticator manager so that {@value #CONFIGURED_AUTHENTICATOR} resolves to the given authenticator.
     */
    private MockedStatic<ApplicationAuthenticatorManager> mockAuthenticatorManager(
            ApplicationAuthenticator authenticator) throws FrameworkException {

        ApplicationAuthenticatorManager manager = mock(ApplicationAuthenticatorManager.class);
        when(manager.getApplicationAuthenticatorByName(any(), any())).thenReturn(authenticator);
        MockedStatic<ApplicationAuthenticatorManager> mockedManager =
                mockStatic(ApplicationAuthenticatorManager.class);
        mockedManager.when(ApplicationAuthenticatorManager::getInstance).thenReturn(manager);
        return mockedManager;
    }

    private ApplicationAuthenticator satisfiedAuthenticator() throws AuthenticationFailedException {

        ApplicationAuthenticator authenticator = mock(ApplicationAuthenticator.class);
        when(authenticator.getName()).thenReturn(CONFIGURED_AUTHENTICATOR);
        when(authenticator.isSatisfyAuthenticatorPrerequisites(any(), any())).thenReturn(true);
        return authenticator;
    }

    @Test
    public void testRestoreConfiguredAuthenticatorSkippedWhenFlagIsNotSet() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(false, true);
        StepConfig liveStep = liveStepOf(context);

        AuthenticatorConfig restored = defaultStepHandler.restoreConfiguredAuthenticator(
                request, context, liveStep, CONFIGURED_AUTHENTICATOR);

        Assert.assertNull(restored, "No option should be restored while the flag is not set.");
        Assert.assertEquals(liveStep.getAuthenticatorList().size(), 1,
                "The live step should be left as the script narrowed it.");
    }

    @Test
    public void testRestoreConfiguredAuthenticatorAddsTheConfiguredOption() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            AuthenticatorConfig restored = defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR);

            Assert.assertNotNull(restored, "The configured option should be restored.");
            Assert.assertEquals(restored.getName(), CONFIGURED_AUTHENTICATOR);
            Assert.assertNotNull(restored.getApplicationAuthenticator(),
                    "The restored option should carry a freshly resolved authenticator.");
            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 2,
                    "The restored option should be added to the live step.");
            Assert.assertSame(liveStep.getAuthenticatorList().get(1), restored);
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorDoesNotShareTheConfiguredObject() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        AuthenticatorConfig configured = configuredStepOf(context).getAuthenticatorList().get(1);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            AuthenticatorConfig restored = defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR);

            Assert.assertNotSame(restored, configured,
                    "The restored option must be a copy, since the live step is stripped when the context is " +
                            "optimized.");
            // Simulate what the authentication context optimizer does to the live step.
            restored.setApplicationAuthenticator(null);
            restored.setIdPs(null);
            restored.setIdPNames(null);

            Assert.assertNotNull(configured.getApplicationAuthenticator(),
                    "The application's own step configuration must survive the optimization of the live step.");
            Assert.assertNotNull(configured.getIdps());
            Assert.assertNotNull(configured.getIdpNames());
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorWhenNotConfiguredForTheStep() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            Assert.assertNull(defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, "sms-otp-authenticator"),
                    "An authenticator the application did not configure for the step must not be restored.");
            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 1);
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorWithoutAnAuthenticationGraph() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, false);
        StepConfig liveStep = liveStepOf(context);

        Assert.assertNull(defaultStepHandler.restoreConfiguredAuthenticator(
                request, context, liveStep, CONFIGURED_AUTHENTICATOR),
                "An application without an authentication script has nothing to restore from.");
        Assert.assertEquals(liveStep.getAuthenticatorList().size(), 1);
    }

    @Test
    public void testRestoreConfiguredAuthenticatorWhenItCannotBeResolved() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored = mockAuthenticatorManager(null)) {
            Assert.assertNull(defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR));
            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 1,
                    "An option without a resolved authenticator must never be added to the step.");
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorWhenPrerequisitesAreNotSatisfied() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        ApplicationAuthenticator authenticator = mock(ApplicationAuthenticator.class);
        when(authenticator.isSatisfyAuthenticatorPrerequisites(any(), any())).thenReturn(false);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored = mockAuthenticatorManager(authenticator)) {
            Assert.assertNull(defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR));
            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 1);
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorIsIdempotent() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            defaultStepHandler.restoreConfiguredAuthenticator(request, context, liveStep, CONFIGURED_AUTHENTICATOR);
            defaultStepHandler.restoreConfiguredAuthenticator(request, context, liveStep, CONFIGURED_AUTHENTICATOR);

            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 2,
                    "Restoring the same option twice should not add it twice.");
        }
    }

    @Test
    public void testRestoreConfiguredIdpAddsTheConfiguredIdp() {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        AuthenticatorConfig liveTotp = new AuthenticatorConfig(CONFIGURED_AUTHENTICATOR, true, new HashMap<>());
        liveTotp.setIdPs(new HashMap<>());
        liveTotp.setIdPNames(new ArrayList<>());
        liveStep.getAuthenticatorList().add(liveTotp);

        defaultStepHandler.restoreConfiguredIdp(context, liveStep, liveTotp, "LOCAL");

        Assert.assertNotNull(liveTotp.getIdps().get("LOCAL"), "The configured identity provider should be restored.");
        Assert.assertTrue(liveTotp.getIdpNames().contains("LOCAL"));
    }

    @Test
    public void testRestoreConfiguredIdpSkippedWhenFlagIsNotSet() {

        AuthenticationContext context = buildNarrowedStepContext(false, true);
        StepConfig liveStep = liveStepOf(context);
        AuthenticatorConfig liveTotp = new AuthenticatorConfig(CONFIGURED_AUTHENTICATOR, true, new HashMap<>());
        liveTotp.setIdPs(new HashMap<>());
        liveTotp.setIdPNames(new ArrayList<>());

        defaultStepHandler.restoreConfiguredIdp(context, liveStep, liveTotp, "LOCAL");

        Assert.assertTrue(liveTotp.getIdps().isEmpty(),
                "No identity provider should be restored while the flag is not set.");
    }

    @Test
    public void testRestoreConfiguredAuthenticatorReplacesAnUnresolvedStepEntry() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        // An entry the step holds under the same name, but whose authenticator the step could not resolve.
        AuthenticatorConfig unresolved = new AuthenticatorConfig(CONFIGURED_AUTHENTICATOR, true, new HashMap<>());
        liveStep.getAuthenticatorList().add(unresolved);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            AuthenticatorConfig restored = defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR);

            Assert.assertNotNull(restored);
            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 2,
                    "The unresolved entry should be replaced rather than added beside.");
            Assert.assertFalse(liveStep.getAuthenticatorList().contains(unresolved),
                    "The entry the step could not resolve should be gone.");
            Assert.assertTrue(liveStep.getAuthenticatorList().contains(restored),
                    "The next request must be able to resolve the restored option from the step.");
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorKeepsAResolvedStepEntry() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        AuthenticatorConfig resolved = new AuthenticatorConfig(CONFIGURED_AUTHENTICATOR, true, new HashMap<>());
        resolved.setApplicationAuthenticator(mock(ApplicationAuthenticator.class));
        liveStep.getAuthenticatorList().add(resolved);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            defaultStepHandler.restoreConfiguredAuthenticator(request, context, liveStep, CONFIGURED_AUTHENTICATOR);

            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 2);
            Assert.assertTrue(liveStep.getAuthenticatorList().contains(resolved),
                    "An entry the step can already resolve should be left alone.");
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorCarriesTheTenantDomain() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        context.setTenantDomain("abc.com");
        StepConfig liveStep = liveStepOf(context);

        try (MockedStatic<ApplicationAuthenticatorManager> ignored =
                     mockAuthenticatorManager(satisfiedAuthenticator())) {
            AuthenticatorConfig restored = defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR);

            Assert.assertEquals(restored.getTenantDomain(), "abc.com",
                    "The restored option should carry the tenant domain the context optimizer needs.");
        }
    }

    @Test
    public void testRestoreConfiguredAuthenticatorWhenTheLookupFails() throws Exception {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        ApplicationAuthenticatorManager manager = mock(ApplicationAuthenticatorManager.class);
        when(manager.getApplicationAuthenticatorByName(any(), any()))
                .thenThrow(new FrameworkException("Error while getting the authenticator."));

        try (MockedStatic<ApplicationAuthenticatorManager> mockedManager =
                     mockStatic(ApplicationAuthenticatorManager.class)) {
            mockedManager.when(ApplicationAuthenticatorManager::getInstance).thenReturn(manager);

            Assert.assertNull(defaultStepHandler.restoreConfiguredAuthenticator(
                    request, context, liveStep, CONFIGURED_AUTHENTICATOR),
                    "A failed lookup should leave the selection invalid rather than raise a server error.");
            Assert.assertEquals(liveStep.getAuthenticatorList().size(), 1);
        }
    }

    @Test
    public void testRestoreConfiguredIdpWithoutAnIdpMap() {

        AuthenticationContext context = buildNarrowedStepContext(true, true);
        StepConfig liveStep = liveStepOf(context);
        AuthenticatorConfig liveTotp = new AuthenticatorConfig(CONFIGURED_AUTHENTICATOR, true, new HashMap<>());
        liveTotp.setIdPs(null);

        defaultStepHandler.restoreConfiguredIdp(context, liveStep, liveTotp, "LOCAL");

        Assert.assertNull(liveTotp.getIdps(),
                "An authenticator configuration without an identity provider map should be left alone.");
    }

    private static final String OPTION_PAGE =
            "https://localhost:9443/authenticationendpoint/login.do?sessionDataKey=k";
    private static final String THREE_OPTIONS =
            "sms-otp-authenticator:LOCAL;totp:LOCAL;email-otp-authenticator:LOCAL";

    private String optionPageWith(String encodedOptions, boolean withTrailingParam) {

        return OPTION_PAGE + "&authenticators=" + encodedOptions + (withTrailingParam ? "&sp=app" : "");
    }

    @DataProvider(name = "staleMultiOptionURIData")
    public Object[][] staleMultiOptionURIData() {

        String encodedThree = "sms-otp-authenticator%3ALOCAL%3Btotp%3ALOCAL%3Bemail-otp-authenticator%3ALOCAL";

        return new Object[][] {
                {"Keeps the URI when its options are the options of the current step",
                        optionPageWith(encodedThree, true), THREE_OPTIONS, true},
                {"Keeps the URI when the option list is the last query param",
                        optionPageWith(encodedThree, false), THREE_OPTIONS, true},
                {"Keeps the URI when the options are the same in a different order",
                        optionPageWith(encodedThree, true),
                        "email-otp-authenticator:LOCAL;sms-otp-authenticator:LOCAL;totp:LOCAL", true},
                {"Hides the URI when the script narrowed the current step to a single option",
                        optionPageWith(encodedThree, true), "email-otp-authenticator:LOCAL", false},
                {"Hides the URI when the current step dropped one of the options",
                        optionPageWith(encodedThree, true), "sms-otp-authenticator:LOCAL;totp:LOCAL", false},
                {"Hides the URI when the current step has an option the URI does not carry",
                        optionPageWith(encodedThree, true), THREE_OPTIONS + ";backup-code-authenticator:LOCAL", false},
                {"Keeps the URI when it carries no option list",
                        OPTION_PAGE + "&sp=app", THREE_OPTIONS, true},
                {"Keeps the URI when the step has no option list",
                        optionPageWith(encodedThree, true), "", true},
                {"Keeps the URI when the request carries none",
                        null, THREE_OPTIONS, true},
                {"Keeps the URI when its option list cannot be decoded",
                        optionPageWith("sms-otp-authenticator%zz", true), THREE_OPTIONS, true},
        };
    }

    @Test(dataProvider = "staleMultiOptionURIData",
            description = "hideStaleMultiOptionURI hides the URI only when it is not for the current step")
    public void testHideStaleMultiOptionURI(String scenario, String multiOptionURI, String authenticatorNames,
                                            boolean expectVisible) {

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI)).thenReturn(multiOptionURI);

        HttpServletRequest result =
                new DefaultStepHandler().hideStaleMultiOptionURI(request, new StepConfig(), authenticatorNames);

        if (expectVisible) {
            Assert.assertSame(result, request, scenario + " - the request should not be wrapped");
            Assert.assertEquals(result.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI),
                    multiOptionURI, scenario);
        } else {
            Assert.assertNull(result.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI), scenario);
        }
    }

    @Test(description = "hideStaleMultiOptionURI leaves the other parameters of the request readable")
    public void testHideStaleMultiOptionURIKeepsOtherParams() {

        String multiOptionURI = OPTION_PAGE + "&authenticators=sms-otp-authenticator%3ALOCAL%3Btotp%3ALOCAL";
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI)).thenReturn(multiOptionURI);
        when(request.getParameter("sessionDataKey")).thenReturn("k");

        HttpServletRequest result = new DefaultStepHandler()
                .hideStaleMultiOptionURI(request, new StepConfig(), "email-otp-authenticator:LOCAL");

        Assert.assertNull(result.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI));
        Assert.assertEquals(result.getParameter("sessionDataKey"), "k");
    }

    @Test(description = "hideStaleMultiOptionURI keeps the URI of a step that keeps every option selectable")
    public void testHideStaleMultiOptionURIOfAnAllOptionsSelectableStep() {

        String multiOptionURI =
                optionPageWith("sms-otp-authenticator%3ALOCAL%3Btotp%3ALOCAL%3Bemail-otp-authenticator%3ALOCAL", true);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI)).thenReturn(multiOptionURI);
        StepConfig stepConfig = new StepConfig();
        stepConfig.setAllAuthenticationOptionsSelectable(true);

        HttpServletRequest result = new DefaultStepHandler()
                .hideStaleMultiOptionURI(request, stepConfig, "email-otp-authenticator:LOCAL");

        Assert.assertSame(result, request,
                "The request of a step that keeps every configured option selectable should not be wrapped.");
        Assert.assertEquals(result.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI), multiOptionURI,
                "The option list of a step that keeps every configured option selectable should be kept.");
    }
}

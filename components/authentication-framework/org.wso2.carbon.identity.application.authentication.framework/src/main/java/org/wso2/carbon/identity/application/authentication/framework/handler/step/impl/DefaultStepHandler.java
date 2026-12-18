/*
 * Copyright (c) 2013-2026, WSO2 LLC. (http://www.wso2.com).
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

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.collections.MapUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.commons.lang.exception.ExceptionUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.http.NameValuePair;
import org.apache.http.client.utils.URIBuilder;
import org.wso2.carbon.CarbonConstants;
import org.wso2.carbon.context.PrivilegedCarbonContext;
import org.wso2.carbon.identity.application.authentication.framework.ApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.AuthenticationFlowHandler;
import org.wso2.carbon.identity.application.authentication.framework.AuthenticatorFlowStatus;
import org.wso2.carbon.identity.application.authentication.framework.FederatedApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.LocalApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.config.ConfigurationFacade;
import org.wso2.carbon.identity.application.authentication.framework.config.builder.FileBasedConfigurationBuilder;
import org.wso2.carbon.identity.application.authentication.framework.config.model.AuthenticatorConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.ExternalIdPConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.SequenceConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.StepConfig;
import org.wso2.carbon.identity.application.authentication.framework.context.AuthHistory;
import org.wso2.carbon.identity.application.authentication.framework.context.AuthenticationContext;
import org.wso2.carbon.identity.application.authentication.framework.exception.AuthenticationFailedException;
import org.wso2.carbon.identity.application.authentication.framework.exception.DuplicatedAuthUserException;
import org.wso2.carbon.identity.application.authentication.framework.exception.FrameworkException;
import org.wso2.carbon.identity.application.authentication.framework.exception.InvalidCredentialsException;
import org.wso2.carbon.identity.application.authentication.framework.exception.LogoutFailedException;
import org.wso2.carbon.identity.application.authentication.framework.exception.UserIdNotFoundException;
import org.wso2.carbon.identity.application.authentication.framework.exception.UserSessionException;
import org.wso2.carbon.identity.application.authentication.framework.handler.step.StepHandler;
import org.wso2.carbon.identity.application.authentication.framework.inbound.FrameworkClientException;
import org.wso2.carbon.identity.application.authentication.framework.internal.core.ApplicationAuthenticatorManager;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedIdPData;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedUser;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticationResult;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatorData;
import org.wso2.carbon.identity.application.authentication.framework.model.CommonAuthRequestWrapper;
import org.wso2.carbon.identity.application.authentication.framework.model.CommonAuthResponseWrapper;
import org.wso2.carbon.identity.application.authentication.framework.store.UserSessionStore;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkUtils;
import org.wso2.carbon.identity.application.authentication.framework.util.auth.service.AuthServiceConstants;
import org.wso2.carbon.identity.application.common.ApplicationAuthenticatorService;
import org.wso2.carbon.identity.application.common.exception.AuthenticatorMgtException;
import org.wso2.carbon.identity.application.common.model.ClaimMapping;
import org.wso2.carbon.identity.application.common.model.IdentityProvider;
import org.wso2.carbon.identity.application.common.model.LocalAuthenticatorConfig;
import org.wso2.carbon.identity.application.common.model.Property;
import org.wso2.carbon.identity.application.common.model.User;
import org.wso2.carbon.identity.base.AuthenticatorPropertyConstants;
import org.wso2.carbon.identity.base.IdentityRuntimeException;
import org.wso2.carbon.identity.central.log.mgt.utils.LogConstants;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.identity.core.ServiceURLBuilder;
import org.wso2.carbon.identity.core.URLBuilderException;
import org.wso2.carbon.identity.core.model.IdentityErrorMsgContext;
import org.wso2.carbon.identity.core.util.IdentityCoreConstants;
import org.wso2.carbon.identity.core.util.IdentityTenantUtil;
import org.wso2.carbon.identity.core.util.IdentityUtil;
import org.wso2.carbon.identity.event.IdentityEventConstants;
import org.wso2.carbon.identity.flow.mgt.Constants;
import org.wso2.carbon.identity.flow.mgt.exception.FlowMgtServerException;
import org.wso2.carbon.identity.flow.mgt.utils.FlowMgtConfigUtils;
import org.wso2.carbon.idp.mgt.IdentityProviderManagementException;
import org.wso2.carbon.user.core.UserCoreConstants;
import org.wso2.carbon.user.core.UserStoreClientException;
import org.wso2.carbon.utils.DiagnosticLog;

import java.io.IOException;
import java.io.Serializable;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.BASIC_AUTH_MECHANISM;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.ORGANIZATION_IDENTIFIER_HANDLER;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.OrgDiscoveryInputParameters.LOGIN_HINT;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.OrgDiscoveryInputParameters.ORG_DISCOVERY_TYPE;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.OrgDiscoveryInputParameters.ORG_HANDLE;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.OrgDiscoveryInputParameters.ORG_ID;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.OrgDiscoveryInputParameters.ORG_NAME;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkErrorConstants.ErrorMessages.ERROR_INVALID_AUTHENTICATOR;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkErrorConstants.ErrorMessages.ERROR_INVALID_USER_ASSERTION;
import static org.wso2.carbon.identity.base.IdentityConstants.FEDERATED_IDP_SESSION_ID;

/**
 * Default implementation of the authentication step handler.
 */
public class DefaultStepHandler implements StepHandler {

    private static final Log LOG = LogFactory.getLog(DefaultStepHandler.class);
    private static volatile DefaultStepHandler instance;
    private static final String RE_CAPTCHA_USER_DOMAIN = "user-domain-recaptcha";
    private static final String AUTHENTICATORS_QUERY_PARAM = "authenticators=";
    private static final String OPTION_SEPARATOR = ";";
    Log audit = CarbonConstants.AUDIT_LOG;
    private static final String AUDIT_MESSAGE = "Initiator : %s | Action : %s | Target : %s | Data : { %s } | Result "
            + ": %s ";
    private static final String SUCCESS = "Success";
    private static final String FAILURE = "Failure";

    private static final String USERNAME = "username";
    private static final String MULTI_OPTION_BASIC_AUTHENTICATOR = "multiOptionBasicAuthenticator";

    public static DefaultStepHandler getInstance() {

        if (instance == null) {
            synchronized (DefaultStepHandler.class) {
                if (instance == null) {
                    instance = new DefaultStepHandler();
                }
            }
        }

        return instance;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AuthenticationContext context) throws FrameworkException {

        if (context.getAnalyticsData(FrameworkConstants.AnalyticsData.CURRENT_AUTHENTICATOR_START_TIME) == null) {
            context.setAnalyticsData(FrameworkConstants.AnalyticsData.CURRENT_AUTHENTICATOR_START_TIME,
                    System.currentTimeMillis());
        }

        StepConfig stepConfig = context.getSequenceConfig().getStepMap()
                .get(context.getCurrentStep());

        Optional<String> appName = FrameworkUtils.getApplicationName(context);
        appName.ifPresent(name ->
                PrivilegedCarbonContext.getThreadLocalCarbonContext().setApplicationName(name));
        Optional<String> appResourceId = FrameworkUtils.getApplicationResourceId(context);
        appResourceId.ifPresent(resourceId ->
                IdentityUtil.threadLocalProperties.get().put(
                        IdentityEventConstants.EventProperty.SERVICE_PROVIDER_UUID, resourceId));
        List<AuthenticatorConfig> authConfigList = stepConfig.getAuthenticatorList();

        String authenticatorNames = FrameworkUtils.getAuthenticatorIdPMappingString(authConfigList);

        /*
         The browser carries the multi option URI of the option page it came from. When an authentication script has
         changed the options of the step since that page was rendered, the URI offers options the step no longer has.
         It is hidden here, before anything that builds a page out of the request reads it.
         */
        request = hideStaleMultiOptionURI(request, stepConfig, authenticatorNames);

        String loginPage = ConfigurationFacade.getInstance().getAuthenticationEndpointURL();

        String fidp = request.getParameter(FrameworkConstants.RequestParams.FEDERATED_IDP);

        Map<String, AuthenticatedIdPData> authenticatedIdPs = context.getCurrentAuthenticatedIdPs();

        // If there are no current authenticated IDPs, it means no authentication has been taken place yet.
        // So see whether there are previously authenticated IDPs for this session.
        // NOTE : currentAuthenticatedIdPs (if not null) always contains the previousAuthenticatedIdPs
        if (MapUtils.isEmpty(authenticatedIdPs)) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("No current authenticated IDPs in the authentication context. " +
                        "Continuing with the previous authenticated IDPs");
            }
            authenticatedIdPs = context.getPreviousAuthenticatedIdPs();
        }

        if (LOG.isDebugEnabled()) {
            if (MapUtils.isEmpty(authenticatedIdPs)) {
                LOG.debug("No previous authenticated IDPs found in the authentication context.");
            } else {
                LOG.debug(String.format("Found authenticated IdPs. Count: %d", authenticatedIdPs.size()));
                if (LoggerUtils.isDiagnosticLogsEnabled()) {
                    DiagnosticLog.DiagnosticLogBuilder diagnosticLogBuilder = new DiagnosticLog.DiagnosticLogBuilder(
                            FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                            FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_REQUEST)
                            .inputParam(LogConstants.InputKeys.APPLICATION_NAME, context.getServiceProviderName())
                            .inputParam(LogConstants.InputKeys.TENANT_DOMAIN, context.getTenantDomain())
                            .inputParam(FrameworkConstants.LogConstants.COUNT, authenticatedIdPs.size());
                    Map<String, Object> idpMap = new HashMap<>();
                    authenticatedIdPs.forEach((key, value) -> idpMap.put(key, value.getAuthenticators().stream().map(
                            AuthenticatorConfig::getName).collect(Collectors.toList())));
                    diagnosticLogBuilder.inputParam(FrameworkConstants.LogConstants.AUTHENTICATED_IDPS, idpMap)
                            .resultMessage("Authenticated IDPs found.")
                            .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION)
                            .resultStatus(DiagnosticLog.ResultStatus.SUCCESS);
                    LoggerUtils.triggerDiagnosticLogEvent(diagnosticLogBuilder);
                }
            }
        }

        if (context.isPassiveAuthenticate() && MapUtils.isNotEmpty(context.getAuthenticatedIdPsOfApp())) {
            authenticatedIdPs = context.getAuthenticatedIdPsOfApp();
        }
        Map<String, AuthenticatorConfig> authenticatedStepIdps = FrameworkUtils
                .getAuthenticatedStepIdPs(stepConfig, authenticatedIdPs);

        // check passive authentication
        if (context.isPassiveAuthenticate()) {
            if (authenticatedStepIdps.isEmpty()) {
                context.setRequestAuthenticated(false);
            } else {
                String authenticatedIdP = authenticatedStepIdps.entrySet().iterator().next().getKey();
                AuthenticatedIdPData authenticatedIdPData = authenticatedIdPs.get(authenticatedIdP);
                populateStepConfigWithAuthenticationDetails(stepConfig, authenticatedIdPData, authenticatedStepIdps
                        .get(authenticatedIdP));
                request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus
                        .SUCCESS_COMPLETED);
            }

            stepConfig.setCompleted(true);
            return;
        } else {
            long authTime = 0;
            String maxAgeParam = request.getParameter(FrameworkConstants.RequestParams.MAX_AGE);
            if (StringUtils.isNotBlank(maxAgeParam) && StringUtils.isNotBlank(context.getSessionIdentifier())) {
                String loginTenantDomain = context.getLoginTenantDomain();
                long maxAge = Long.parseLong((maxAgeParam));
                if (FrameworkUtils.getSessionContextFromCache(context.getSessionIdentifier(), loginTenantDomain)
                        .getProperty(FrameworkConstants.UPDATED_TIMESTAMP) != null) {
                    authTime = Long.parseLong(FrameworkUtils.getSessionContextFromCache(context.getSessionIdentifier(),
                            loginTenantDomain).getProperty(FrameworkConstants.UPDATED_TIMESTAMP).toString());
                } else {
                    authTime = Long.parseLong(FrameworkUtils.getSessionContextFromCache(context.getSessionIdentifier(),
                            loginTenantDomain).getProperty(FrameworkConstants.CREATED_TIMESTAMP).toString());
                }
                long currentTime = System.currentTimeMillis();
                if (maxAge < (currentTime - authTime) / 1000) {
                    context.setForceAuthenticate(true);
                } else {
                    context.setPreviousAuthTime(true);
                }
            }
        }

        if (request.getParameter(FrameworkConstants.RequestParams.USER_ABORT) != null
                && Boolean.parseBoolean(request.getParameter(FrameworkConstants.RequestParams.USER_ABORT))) {
            request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus
                    .USER_ABORT);
            stepConfig.setCompleted(true);
            // The step is completed without the authenticator succeeding, hence the request is not authenticated.
            context.setRequestAuthenticated(false);
            return;
        }

        if (stepConfig.getOrder() == 1 && canHandleOrgDiscovery(request, context, authConfigList)) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Organization discovery parameters found in the request and sequence can handle " +
                        "the organization discovery. Initiating organization login with discovery parameters.");
            }
            handleOrganizationDiscovery(request, response, context);
            return;
        } else if (fidp != null && stepConfig.getOrder() == 1) {
            // if request has fidp param and if this is the first step.
            handleHomeRealmDiscovery(request, response, context);
            return;
        } else if (context.isReturning()) {
            // if this is a request from the multi-option page
            if (request.getParameter(FrameworkConstants.RequestParams.AUTHENTICATOR) != null
                    && !request.getParameter(FrameworkConstants.RequestParams.AUTHENTICATOR)
                    .isEmpty()) {
                handleRequestFromLoginPage(request, response, context);
                return;
            } else {
                // if this is a response from external parties (e.g. federated IdPs)
                handleResponse(request, response, context);
                return;
            }
        } else if (ConfigurationFacade.getInstance().isDumbMode() && authenticatedIdPs.isEmpty()) {
            // If dumbMode is enabled and no previous authenticated IDPs exist we redirect for Home Realm Discovery.

            if (LOG.isDebugEnabled()) {
                LOG.debug("Executing in Dumb mode");
            }

            try {
                request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus.INCOMPLETE);
                response.sendRedirect(loginPage
                        + ("?" + context.getContextIdIncludedQueryParams()) + "&authenticators="
                        + URLEncoder.encode(authenticatorNames, "UTF-8") + "&hrd=true");
            } catch (IOException e) {
                throw new FrameworkException(e.getMessage(), e);
            }
        } else {

            if (!(context.isForceAuthenticate() || stepConfig.isForced()) && !authenticatedStepIdps.isEmpty()) {

                Map.Entry<String, AuthenticatorConfig> entry = authenticatedStepIdps.entrySet()
                        .iterator().next();
                String idp = entry.getKey();
                AuthenticatorConfig authenticatorConfig = entry.getValue();
                /**
                 * TODO: This organization login specific logic should be moved out of authentication framework.
                 * This is tracked with https://github.com/wso2/product-is/issues/15922
                 */
                boolean isOrganizationLogin = isLoggedInWithOrganizationLogin(authenticatorConfig);

                if (context.isReAuthenticate() || isOrganizationLogin) {

                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Re-authenticating with " + idp + " IdP");
                    }

                    try {
                        context.setExternalIdP(ConfigurationFacade.getInstance().getIdPConfigByName(
                                idp, context.getTenantDomain()));
                    } catch (IdentityProviderManagementException e) {
                        LOG.error("Exception while getting IdP by name", e);
                    }

                    if (isOrganizationLogin) {
                        AuthenticatedIdPData authenticatedIdPData = authenticatedIdPs.get(idp);
                        setLoggedInOrgIdInRequest(authenticatedIdPData, request);
                    }
                    doAuthentication(request, response, context, authenticatorConfig);
                    return;
                } else {

                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Already authenticated. Skipping the step");
                    }
                    if (LoggerUtils.isDiagnosticLogsEnabled()) {
                        Map<String, Object> authenticatedStepIdpMap = new HashMap<>();
                        authenticatedStepIdps.forEach((key, value) ->
                                    Optional.ofNullable(value.getApplicationAuthenticator())
                                            .ifPresent(authenticator ->
                                                    authenticatedStepIdpMap.put(key, authenticator.getName()))
                        );
                        LoggerUtils.triggerDiagnosticLogEvent(new DiagnosticLog.DiagnosticLogBuilder(
                                FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                                FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_REQUEST)
                                .inputParam(LogConstants.InputKeys.APPLICATION_NAME, context.getServiceProviderName())
                                .inputParam(LogConstants.InputKeys.TENANT_DOMAIN, context.getTenantDomain())
                                .inputParam(LogConstants.InputKeys.STEP, stepConfig.getOrder())
                                .inputParam(FrameworkConstants.LogConstants.AUTHENTICATED_IDPS, authenticatedStepIdpMap)
                                .resultMessage("Already authenticated. Skipping the step.")
                                .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION)
                                .resultStatus(DiagnosticLog.ResultStatus.SUCCESS));
                    }

                    // skip the step if this is a normal request
                    AuthenticatedIdPData authenticatedIdPData = authenticatedIdPs.get(idp);
                    populateStepConfigWithAuthenticationDetails(stepConfig, authenticatedIdPData,
                            authenticatedStepIdps.get(idp));
                    stepConfig.setCompleted(true);
                    // Update the context with authenticated user.
                    if (stepConfig.getAuthenticatedUser() != null) {
                        AuthenticatedUser authenticatedUser = stepConfig.getAuthenticatedUser();
                        if (LOG.isDebugEnabled()) {
                            LOG.debug("Updating authentication context with authenticated user: " +
                                    authenticatedUser.getLoggableMaskedUserId());
                        }
                        context.setSubject(authenticatedUser);
                    }
                    request.setAttribute(
                            FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus.SUCCESS_COMPLETED);
                    return;
                }
            } else {
                // Find if step contains only a single authenticator with a single
                // IdP. If yes, don't send to the multi-option page. Call directly.
                boolean sendToPage = false;
                boolean isAuthFlowHandlerOrBasicAuthInMultiOptionStep = false;
                AuthenticatorConfig authenticatorConfig = null;

                List<AuthenticatorConfig> filteredAuthConfigList = new ArrayList<>();

                /*
                 Check user satisfies all the prerequisites of each authenticator and append only filtered
                 authenticator to the redirection URL.
                */
                for (AuthenticatorConfig authConfig : authConfigList) {
                    ApplicationAuthenticator authenticator = authConfig.getApplicationAuthenticator();
                    try {
                        if (authenticator != null && authenticator
                                .isSatisfyAuthenticatorPrerequisites(request, context)) {
                            filteredAuthConfigList.add(authConfig);
                        }
                    } catch (AuthenticationFailedException e) {
                        throw new FrameworkException(e.getErrorCode(), e.getMessage(), e);
                    }
                }

                /*
                 If filtered autheticator list for the auth step is empty, and unfiltered list is not empty, redirect
                 user to an error page to indicate user does not satisfy pre-requisites any of the authencators
                 configured to the auth step.
                */
                if (filteredAuthConfigList.isEmpty() & !authConfigList.isEmpty()) {
                    try {
                        String errorPage = ConfigurationFacade.getInstance().getAuthenticationEndpointErrorURL();
                        URIBuilder uriBuilder = new URIBuilder(errorPage);

                        if (IdentityTenantUtil.isTenantedSessionsEnabled()) {
                            uriBuilder.addParameter(FrameworkConstants.RequestParams.USER_TENANT_DOMAIN_HINT,
                                    context.getUserTenantDomain());
                        }
                        uriBuilder.addParameter(FrameworkConstants.REQUEST_PARAM_SP, context.getServiceProviderName());
                        uriBuilder.addParameter(FrameworkConstants.REQUEST_PARAM_AUTH_FLOW_ID,
                                context.getContextIdentifier());

                        response.sendRedirect(uriBuilder.build().toString());
                        return;
                    } catch (IOException | URISyntaxException e) {
                        throw new FrameworkException(e.getMessage(), e);
                    }
                }

                // Add Diagnostic logs with the filtered authenticator list information.
                if (LoggerUtils.isDiagnosticLogsEnabled()) {
                    DiagnosticLog.DiagnosticLogBuilder diagLogBuilder = new DiagnosticLog.DiagnosticLogBuilder(
                            FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                            FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_REQUEST);
                    diagLogBuilder.inputParam(LogConstants.InputKeys.STEP, stepConfig.getOrder())
                            .inputParam("Available authenticator list", filteredAuthConfigList.stream().map(
                            AuthenticatorConfig::getName).collect(Collectors.toList()))
                            .resultStatus(DiagnosticLog.ResultStatus.SUCCESS)
                            .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION);
                    diagLogBuilder.resultMessage("Filtered authenticator list for the step " + stepConfig.getOrder());
                    // Adding application related details to diagnostic log.
                    FrameworkUtils.getApplicationResourceId(context).ifPresent(applicationId ->
                            diagLogBuilder.inputParam(LogConstants.InputKeys.APPLICATION_ID, applicationId));
                    FrameworkUtils.getApplicationName(context).ifPresent(applicationName ->
                            diagLogBuilder.inputParam(LogConstants.InputKeys.APPLICATION_NAME, applicationName));
                    LoggerUtils.triggerDiagnosticLogEvent(diagLogBuilder);
                }

                // Are there multiple authenticators?
                if (filteredAuthConfigList.size() > 1) {
                    sendToPage = true;
                    // To identify whether multiple authentication options are available along with an authentication
                    // flow handler or basic authenticator. If available, doAuthentication will be executed before
                    // redirecting to the multi option page.
                    for (AuthenticatorConfig config : filteredAuthConfigList) {
                        if ((config.getApplicationAuthenticator() instanceof AuthenticationFlowHandler) ||
                                (config.getApplicationAuthenticator() instanceof LocalApplicationAuthenticator &&
                                        (BASIC_AUTH_MECHANISM).equalsIgnoreCase(config.getApplicationAuthenticator()
                                                .getAuthMechanism()) && IdentityUtil.getIdentityErrorMsg() == null)) {
                            authenticatorConfig = config;
                            isAuthFlowHandlerOrBasicAuthInMultiOptionStep = true;
                            sendToPage = false;
                            // Store the basic authenticator name so that on auth failure, the API-based flow
                            // can populate auth initiation data on auth failure scenario.
                            if (config.getApplicationAuthenticator() instanceof LocalApplicationAuthenticator &&
                                    (BASIC_AUTH_MECHANISM).equalsIgnoreCase(config.getApplicationAuthenticator()
                                            .getAuthMechanism())) {
                                context.setProperty(MULTI_OPTION_BASIC_AUTHENTICATOR, config.getName());
                            }
                            break;
                        }
                    }
                } else {
                    // Are there multiple IdPs in the single authenticator?
                    authenticatorConfig = filteredAuthConfigList.get(0);
                    if (authenticatorConfig.getIdpNames().size() > 1) {
                        sendToPage = true;
                    }
                }

                if (!isAuthFlowHandlerOrBasicAuthInMultiOptionStep && IdentityUtil.getIdentityErrorMsg() == null &&
                        context.getProperty(MULTI_OPTION_BASIC_AUTHENTICATOR) != null) {
                    context.removeProperty(MULTI_OPTION_BASIC_AUTHENTICATOR);
                }

                if (!sendToPage) {
                    // call directly
                    if (!authenticatorConfig.getIdpNames().isEmpty()) {

                        if (LOG.isDebugEnabled()) {
                            LOG.debug("Step contains only a single IdP. Going to call it directly");
                        }

                        // set the IdP to be called in the context
                        try {
                            context.setExternalIdP(ConfigurationFacade.getInstance()
                                                           .getIdPConfigByName(authenticatorConfig.getIdpNames().get(0),
                                                                               context.getTenantDomain()));
                        } catch (IdentityProviderManagementException e) {
                            LOG.error("Exception while getting IdP by name", e);
                        }
                    }

                    doAuthentication(request, response, context, authenticatorConfig);
                    /* If an authentication flow handler is redirected with incomplete status,
                    it will redirect to multi option page, as multi-option is available */
                    if ((request.getAttribute(FrameworkConstants.RequestParams.FLOW_STATUS)) ==
                            AuthenticatorFlowStatus.INCOMPLETE && isAuthFlowHandlerOrBasicAuthInMultiOptionStep) {
                        sendToMultiOptionPage(stepConfig, request, context, response, authenticatorNames);
                    }
                    return;
                } else {
                    // else send to the multi option page.
                    sendToMultiOptionPage(stepConfig, request, context, response, authenticatorNames);
                    return;
                }
            }
        }
    }

    private void sendToMultiOptionPage(StepConfig stepConfig, HttpServletRequest request, AuthenticationContext context,
                                       HttpServletResponse response, String authenticatorNames)
            throws FrameworkException {

        String loginPage = ConfigurationFacade.getInstance().getAuthenticationEndpointURL();
        if (LOG.isDebugEnabled()) {
            LOG.debug("Sending to the Multi Option page");
        }
        Map<String, String> parameterMap = getAuthenticatorConfig().getParameterMap();
        String showAuthFailureReason = null;
        if (MapUtils.isNotEmpty(parameterMap)) {
            showAuthFailureReason = parameterMap.get(FrameworkConstants.SHOW_AUTHFAILURE_RESON_CONFIG);
            if (LOG.isDebugEnabled()) {
                LOG.debug("showAuthFailureReason has been set as : " + showAuthFailureReason);
            }
        }
        String retryParam = StringUtils.EMPTY;

        if (stepConfig.isRetrying()) {
            context.setCurrentAuthenticator(null);
            retryParam = "&authFailure=true&authFailureMsg=login.fail.message";
        }

        try {
            request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus
                    .INCOMPLETE);
            request.setAttribute(FrameworkConstants.IS_MULTI_OPS_RESPONSE, true);
            response.sendRedirect(getRedirectUrl(request, response, context, authenticatorNames,
                    showAuthFailureReason, retryParam, loginPage));
        } catch (IOException | URISyntaxException e) {
            throw new FrameworkException(e.getMessage(), e);
        }
    }

    private void handleOrganizationDiscovery(HttpServletRequest request, HttpServletResponse response,
                                             AuthenticationContext context)
            throws FrameworkException {

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        StepConfig stepConfig = sequenceConfig.getStepMap().get(context.getCurrentStep());

        // OrganizationIdentifierHandler presence in the step is guaranteed by the caller.
        for (AuthenticatorConfig authConfig : stepConfig.getAuthenticatorList()) {
            ApplicationAuthenticator authenticator = authConfig.getApplicationAuthenticator();
            if (authenticator != null && ORGANIZATION_IDENTIFIER_HANDLER.equals(authenticator.getName())) {
                doAuthentication(request, response, context, authConfig);
                return;
            }
        }
    }

    protected void handleHomeRealmDiscovery(HttpServletRequest request,
                                            HttpServletResponse response, AuthenticationContext context)
            throws FrameworkException {

        if (LOG.isDebugEnabled()) {
            LOG.debug("Request contains fidp parameter. Initiating Home Realm Discovery");
        }

        String domain = request.getParameter(FrameworkConstants.RequestParams.FEDERATED_IDP);

        if (LOG.isDebugEnabled()) {
            LOG.debug("Received domain: " + domain);
        }

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        StepConfig stepConfig = sequenceConfig.getStepMap().get(context.getCurrentStep());
        List<AuthenticatorConfig> authConfigList = stepConfig.getAuthenticatorList();


        String authenticatorNames = FrameworkUtils.getAuthenticatorIdPMappingString(authConfigList);
        String redirectURL = ConfigurationFacade.getInstance().getAuthenticationEndpointURL();

        if (domain.trim().length() == 0) {
            //SP hasn't specified a domain. We assume it wants to get the domain from the user
            try {
                request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus.INCOMPLETE);
                response.sendRedirect(redirectURL
                        + ("?" + context.getContextIdIncludedQueryParams()) + "&authenticators="
                        + URLEncoder.encode(authenticatorNames, "UTF-8") + "&hrd=true");
            } catch (IOException e) {
                throw new FrameworkException(e.getMessage(), e);
            }

            return;
        }
        // call home realm discovery handler to retrieve the realm
        String homeRealm = FrameworkUtils.getHomeRealmDiscoverer().discover(domain);

        if (LOG.isDebugEnabled()) {
            LOG.debug("Home realm discovered: " + homeRealm);
        }

        // try to find an IdP with the retrieved realm
        ExternalIdPConfig externalIdPConfig = null;
        try {
             externalIdPConfig = ConfigurationFacade.getInstance()
                .getIdPConfigByRealm(homeRealm, context.getTenantDomain());
        } catch (IdentityProviderManagementException e) {
            LOG.error("Exception while getting IdP by realm", e);
        }
        // if an IdP exists
        if (externalIdPConfig != null) {
            String idpName = externalIdPConfig.getIdPName();

            if (LOG.isDebugEnabled()) {
                LOG.debug("Found IdP of the realm: " + idpName);
            }

            Map<String, AuthenticatedIdPData> authenticatedIdPs = context.getPreviousAuthenticatedIdPs();
            Map<String, AuthenticatorConfig> authenticatedStepIdps = FrameworkUtils
                    .getAuthenticatedStepIdPs(stepConfig, authenticatedIdPs);

            if (authenticatedStepIdps.containsKey(idpName)
                    && !(context.isForceAuthenticate() || stepConfig.isForced())
                    && !context.isReAuthenticate()
                    && !FrameworkConstants.ORGANIZATION_LOGIN_HOME_REALM_IDENTIFIER.equals(homeRealm)) {
                // skip the step if this is a normal request
                AuthenticatedIdPData authenticatedIdPData = authenticatedIdPs.get(idpName);
                populateStepConfigWithAuthenticationDetails(stepConfig, authenticatedIdPData, authenticatedStepIdps
                        .get(idpName));
                stepConfig.setCompleted(true);
                //add authenticated idp data to the session wise map
                context.getCurrentAuthenticatedIdPs().put(idpName, authenticatedIdPData);
                return;
            }

            // try to find an authenticator of the current step, that is mapped to the IdP
            for (AuthenticatorConfig authConfig : authConfigList) {
                // if found
                if (authConfig.getIdpNames().contains(idpName)) {
                    context.setExternalIdP(externalIdPConfig);
                    doAuthentication(request, response, context, authConfig);
                    return;
                }
            }
        }

        if (LOG.isDebugEnabled()) {
            LOG.debug("An IdP was not found for the sent domain. Sending to the domain page");
        }

        String errorMsg = "domain.unknown";

        try {
            request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus.INCOMPLETE);
            response.sendRedirect(redirectURL + ("?" + context.getContextIdIncludedQueryParams())
                    + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + "&authFailure=true"
                    + "&authFailureMsg=" + errorMsg + "&hrd=true");
        } catch (IOException e) {
            throw new FrameworkException(e.getMessage(), e);
        }
    }

    /**
     * Hide the multi option URI of the request when the options it carries are not the options of the step that is
     * being executed.
     *
     * The multi option URI is a snapshot of the option page of the step it was generated for, which the browser
     * carries forward from page to page. An authentication script can change the options of a step after that page
     * is rendered, for example by executing a step with a narrowed down option list from within onFail. The URI then
     * offers options the current step no longer has, and picking one of them fails the login with
     * {@code ERROR_INVALID_AUTHENTICATOR}. Every authenticator appends the URI to the page it renders, so hiding it
     * here keeps a stale option page out of all of them.
     *
     * A step that keeps every authentication option the application configured for it selectable is left alone. Its
     * option list is narrowed for display only, and a pick it does not carry is restored from the application's own
     * step configuration rather than refused, so the wider list the URI offers is the list that step wants shown.
     *
     * @param request            Request of the step being executed.
     * @param stepConfig         Configuration of the step being executed.
     * @param authenticatorNames Option list of the current step, as it is written to the option page.
     * @return The request as it was, or one that hides the multi option URI when it is not for the current step.
     */
    protected HttpServletRequest hideStaleMultiOptionURI(HttpServletRequest request, StepConfig stepConfig,
                                                         String authenticatorNames) {

        if (stepConfig != null && stepConfig.isAllAuthenticationOptionsSelectable()) {
            return request;
        }
        String multiOptionURI = request.getParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI);
        if (StringUtils.isBlank(multiOptionURI) || StringUtils.isBlank(authenticatorNames)) {
            return request;
        }
        String optionsInURI = getAuthenticatorsOfMultiOptionURI(multiOptionURI);
        if (StringUtils.isBlank(optionsInURI) || CollectionUtils.isEqualCollection(
                Arrays.asList(optionsInURI.split(OPTION_SEPARATOR)),
                Arrays.asList(authenticatorNames.split(OPTION_SEPARATOR)))) {
            return request;
        }
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format("Hiding the multi option URI, since the options it carries, %s, are not the " +
                    "options of the current step, %s.", optionsInURI, authenticatorNames));
        }
        CommonAuthRequestWrapper requestWithoutMultiOptionURI = new CommonAuthRequestWrapper(request);
        requestWithoutMultiOptionURI.setParameter(FrameworkConstants.RequestParams.MULTI_OPTION_URI, null);
        return requestWithoutMultiOptionURI;
    }

    /**
     * Read the option list carried in the multi option URI, in the form it is written to the option page by this
     * class. The value is decoded, since the URI carries it encoded within the query param of the page.
     *
     * @param multiOptionURI Multi option URI taken from the request.
     * @return The option list, empty when the URI does not carry one.
     */
    private String getAuthenticatorsOfMultiOptionURI(String multiOptionURI) {

        int startIndex = multiOptionURI.indexOf(AUTHENTICATORS_QUERY_PARAM);
        if (startIndex == -1) {
            return StringUtils.EMPTY;
        }
        String options = multiOptionURI.substring(startIndex + AUTHENTICATORS_QUERY_PARAM.length());
        int endIndex = options.indexOf('&');
        if (endIndex != -1) {
            options = options.substring(0, endIndex);
        }
        try {
            return URLDecoder.decode(options, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            // The option list is not decodable, hence it is not compared with the options of the current step.
            if (LOG.isDebugEnabled()) {
                LOG.debug("Could not decode the option list carried in the multi option URI.", e);
            }
            return StringUtils.EMPTY;
        }
    }

    protected void handleRequestFromLoginPage(HttpServletRequest request,
                                              HttpServletResponse response, AuthenticationContext context)
            throws FrameworkException {

        if (LOG.isDebugEnabled()) {
            LOG.debug("Relieved a request from the multi option page");
        }

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        int currentStep = context.getCurrentStep();
        StepConfig stepConfig = sequenceConfig.getStepMap().get(currentStep);

        // if request from the login page with a selected IdP
        String selectedIdp = request.getParameter(FrameworkConstants.RequestParams.IDP);

        if (selectedIdp != null) {

            if (LOG.isDebugEnabled()) {
                LOG.debug("User has selected IdP: " + selectedIdp);
            }

            try {
                ExternalIdPConfig externalIdPConfig = ConfigurationFacade.getInstance()
                    .getIdPConfigByName(selectedIdp, context.getTenantDomain());
                // TODO [IMPORTANT] validate the idp is inside the step.
                context.setExternalIdP(externalIdPConfig);
            } catch (IdentityProviderManagementException e) {
                LOG.error("Exception while getting IdP by name", e);
            }
        }

        // Get the requested authenticator name parameter.
        String requestedAuthenticator = request.getParameter(FrameworkConstants.RequestParams.AUTHENTICATOR);

        AuthenticatorConfig stepAuthenticatorConfig = stepConfig.getAuthenticatorList().stream()
                .filter(ac -> {
                    ApplicationAuthenticator authenticator = ac.getApplicationAuthenticator();
                    return authenticator != null &&
                            authenticator.getName().equalsIgnoreCase(requestedAuthenticator);
                })
                .findFirst()
                .orElse(null);

        if (stepAuthenticatorConfig == null) {
            stepAuthenticatorConfig =
                    restoreConfiguredAuthenticator(request, context, stepConfig, requestedAuthenticator);
        }

        if (stepAuthenticatorConfig == null) {
            throw new FrameworkClientException(ERROR_INVALID_AUTHENTICATOR.getCode(),
                    String.format(ERROR_INVALID_AUTHENTICATOR.getMessage(), requestedAuthenticator));
        }

        if (StringUtils.isNotBlank(selectedIdp) && getIdp(stepAuthenticatorConfig, selectedIdp) == null) {
            restoreConfiguredIdp(context, stepConfig, stepAuthenticatorConfig, selectedIdp);
        }

        if (StringUtils.isNotBlank(selectedIdp) && getIdp(stepAuthenticatorConfig, selectedIdp) == null) {
            if (LOG.isDebugEnabled()) {
                LOG.debug(String.format(
                        "Application authenticators: '%s' do not contain the user selected idp: '%s'",
                        stepAuthenticatorConfig.getIdpNames(), selectedIdp));
            }
            throw new FrameworkException(
                    "Authenticators configured for application and user selected idp do not match. " +
                            "Possible tampering of parameters in login page.");
        }

        doAuthentication(request, response, context, stepAuthenticatorConfig);
    }

    protected void handleResponse(HttpServletRequest request, HttpServletResponse response,
                                  AuthenticationContext context) throws FrameworkException {

        if (LOG.isDebugEnabled()) {
            LOG.debug("Receive a response from the external party");
        }

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        int currentStep = context.getCurrentStep();
        boolean isNoneCanHandle = true;
        StepConfig stepConfig = sequenceConfig.getStepMap().get(currentStep);

        for (AuthenticatorConfig authenticatorConfig : stepConfig.getAuthenticatorList()) {
            ApplicationAuthenticator authenticator = authenticatorConfig
                    .getApplicationAuthenticator();

            /* Call authenticate if the request can be handled by the authenticator.
             When an authenticator using the basic authentication mechanism (e.g., basic or identifierFirst) is engaged,
             its handleRequest method sets setCurrentAuthenticator to the corresponding authenticator. After the user
             submits credentials, the CurrentAuthenticator reset to null in DefaultRequestCoordinator.handle().
             To determine the corresponding authenticator, the system iterates through the authenticators in the step,
             relying on canHandle since currentAuthenticator is null. Custom authenticators always return true for
             canHandle, causing it to be selected even when basic authentication is intended.
             To prevent this, the solution checks if context.getCurrentAuthenticator() is null and ensures the selected
             authenticator is not user-defined. Since custom authenticators always go through
             handleRequestFromLoginPage, this set the selected authenticator to the context.
             */
            if (authenticator != null && authenticator.canHandleRequestFromMultiOptionStep(request, context)
                && ((context.getCurrentAuthenticator() == null
                    && !AuthenticatorPropertyConstants.DefinedByType.USER.equals(authenticator.getDefinedByType()))
                    || authenticator.getName().equals(context.getCurrentAuthenticator()))) {
                isNoneCanHandle = false;

                if (LOG.isDebugEnabled()) {
                    LOG.debug(authenticator.getName() + " can handle the request.");
                }
                if (LoggerUtils.isDiagnosticLogsEnabled()) {
                    LoggerUtils.triggerDiagnosticLogEvent(new DiagnosticLog.DiagnosticLogBuilder(
                            FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                            FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_STEP)
                            .inputParam(LogConstants.InputKeys.APPLICATION_NAME, context.getServiceProviderName())
                            .inputParam(LogConstants.InputKeys.TENANT_DOMAIN, context.getTenantDomain())
                            .inputParam(LogConstants.InputKeys.STEP, currentStep)
                            .resultMessage("Initializing authentication flow.")
                            .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION)
                            .resultStatus(DiagnosticLog.ResultStatus.SUCCESS));
                }

                doAuthentication(request, response, context, authenticatorConfig);
                break;
            }

            // If the authenticator can handle the request with user assertion, we can invoke the authenticator.
            if (authenticator != null && authenticator.canHandleWithUserAssertion(request, response, context)) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug(authenticator.getName() + " can handle the request with user assertion.");
                }
                if (LoggerUtils.isDiagnosticLogsEnabled()) {
                    LoggerUtils.triggerDiagnosticLogEvent(new DiagnosticLog.DiagnosticLogBuilder(
                            FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                            FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_STEP)
                            .inputParam(LogConstants.InputKeys.APPLICATION_NAME,
                                    context.getServiceProviderName())
                            .inputParam(LogConstants.InputKeys.TENANT_DOMAIN,
                                    context.getTenantDomain())
                            .inputParam(LogConstants.InputKeys.STEP, currentStep)
                            .resultMessage("Initializing authentication flow with user assertion.")
                            .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION)
                            .resultStatus(DiagnosticLog.ResultStatus.SUCCESS));
                }
                doAuthentication(request, response, context, authenticatorConfig);
                return;
            }
        }
        if (isNoneCanHandle) {
            if (FrameworkUtils.contextHasUserAssertion(request, context)) {
                throw new FrameworkException(ERROR_INVALID_USER_ASSERTION.getCode(),
                        ERROR_INVALID_USER_ASSERTION.getMessage());
            }
            throw new FrameworkException("No authenticator can handle the request in step :  " + currentStep);
        }
    }

    protected void doAuthentication(HttpServletRequest request, HttpServletResponse response,
                                    AuthenticationContext context, AuthenticatorConfig authenticatorConfig)
            throws FrameworkException {

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        int currentStep = context.getCurrentStep();
        StepConfig stepConfig = sequenceConfig.getStepMap().get(currentStep);
        ApplicationAuthenticator authenticator = authenticatorConfig.getApplicationAuthenticator();

        if (authenticator == null) {
            LOG.error("Authenticator is null for AuthenticatorConfig: " + authenticatorConfig.getName());
            return;
        }

        boolean isAuthenticationRequired;
        try {
            isAuthenticationRequired = authenticator.isAuthenticationRequired(request, response, context);
        } catch (AuthenticationFailedException e) {
            LOG.error("Error while checking if authentication is required for authenticator: " +
                    authenticator.getName(), e);
            throw new FrameworkException(e.getErrorCode(), e.getMessage(), e);
        }

        String idpName = FrameworkConstants.LOCAL_IDP_NAME;
        if (context.getExternalIdP() != null && authenticator instanceof FederatedApplicationAuthenticator) {
            idpName = context.getExternalIdP().getIdPName();
        }
        // Add Diagnostic Logs for the selected authenticator by the user.
        if (LoggerUtils.isDiagnosticLogsEnabled()) {
            DiagnosticLog.DiagnosticLogBuilder diagnosticLogBuilder = new DiagnosticLog.DiagnosticLogBuilder(
                    FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                    FrameworkConstants.LogConstants.ActionIDs.AUTHENTICATION_STEP_EXECUTION);
            diagnosticLogBuilder.inputParam(LogConstants.InputKeys.IDP, idpName)
                    .inputParam("selected authenticator", authenticator.getName())
                    .inputParam(LogConstants.InputKeys.STEP, currentStep)
                    .inputParam(LogConstants.InputKeys.CLIENT_ID, context.getRelyingParty())
                    .resultMessage("Executing the authentication step.")
                    .resultStatus(DiagnosticLog.ResultStatus.SUCCESS)
                    .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION);
            LoggerUtils.triggerDiagnosticLogEvent(diagnosticLogBuilder);

        }
        if (!isAuthenticatorSupportedForAPIBasedFlow(request, context, authenticator)) {
            stepConfig.setCompleted(true);
            return;
        }

        try {
            context.setAuthenticatorProperties(getAuthenticatorPropertyMap(authenticator, context));
            AuthenticatorFlowStatus status;
            if (isAuthenticationRequired) {
                status = authenticator.process(request, response, context);
                if (isOrgDiscoverySuccessful(authenticator, status)) {
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Organization is discovered to initiate an organization login." +
                                " Setting up the necessary flags and returning to execute the organization login.");
                    }
                    context.setSharedAppLoginContextUpdateRequired(true);
                    return;
                }
            } else {
                // If the authenticator does not require authentication based on the assertion, we can skip the process.
                status = AuthenticatorFlowStatus.SUCCESS_COMPLETED;
            }
            request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, status);
            /* If this is an authentication initiation and the authenticator supports API based authentication
             we need to send the auth initiation data in order to support performing API based authentication.*/
            if (status == AuthenticatorFlowStatus.INCOMPLETE) {
                handleAPIBasedAuthenticationData(request, authenticator, context);
            }

            /* Marking the flow as an external call for downstream components.
             This is used to ensure things like additional params are not attached to
             external calls.*/
            if (authenticator instanceof FederatedApplicationAuthenticator) {
                request.setAttribute(FrameworkConstants.IS_EXTERNAL_CALL, true);
            }

            if (LOG.isDebugEnabled()) {
                LOG.debug(authenticator.getName() + " returned: " + status.toString());
            }

            if (status == AuthenticatorFlowStatus.INCOMPLETE) {
                context.setCurrentAuthenticator(authenticator.getName());
                if (LOG.isDebugEnabled()) {
                    LOG.debug(authenticator.getName() + " is redirecting");
                }
                return;
            }

            if (FrameworkUtils.markStepCompletedOnInterrupt()) {
                /*
                 * If the authenticator flow status is FAIL_COMPLETED, USER_ABORT, UNKNOWN or FALLBACK,
                 * we mark the step as completed to avoid skipping the step in the next iterations.
                 * This is done to avoid setting the authentication step status as SUCCESS when there is an invalid
                 * authentication status returned from the authenticator.
                 */
                if (status != AuthenticatorFlowStatus.SUCCESS_COMPLETED) {
                    stepConfig.setCompleted(true);
                    context.setRequestAuthenticated(false);
                    return;
                }
            }

            // Set authorized organization and user resident organization for B2B user logins.
            if (context.getSubject() != null && isLoggedInWithOrganizationLogin(authenticatorConfig)) {
                String userResidentOrganization = resolveUserResidentOrganization(context.getSubject());
                String userAccessingOrganization = resolveUserAccessingOrganization(context.getSubject());
                context.getSubject().setUserResidentOrganization(userResidentOrganization);
                if (StringUtils.isNotBlank(userAccessingOrganization)) {
                    context.getSubject().setAccessingOrganization(userAccessingOrganization);
                } else {
                    context.getSubject().setAccessingOrganization(userResidentOrganization);
                }
            }

            if (context.getSubject() != null && !context.getSubject().isSharedUser() && context.isSharedAppLogin()) {
                String accessingOrgId = context.getOrganizationLoginData().getAccessingOrganization().getId();
                context.getSubject().setAccessingOrganization(accessingOrgId);
                context.getSubject().setUserResidentOrganization(accessingOrgId);
            }

            if (authenticator instanceof FederatedApplicationAuthenticator) {

                if (context.getSubject().getUserName() == null) {
                    // Set subject identifier as the default username for federated users
                    String authenticatedSubjectIdentifier = context.getSubject().getAuthenticatedSubjectIdentifier();
                    context.getSubject().setUserName(authenticatedSubjectIdentifier);
                }

                if (context.getSubject().getFederatedIdPName() == null && context.getExternalIdP() != null) {
                    // Setting identity provider's name
                    context.getSubject().setFederatedIdPName(idpName);
                }

                if (context.getSubject().getTenantDomain() == null) {
                    // Setting service provider's tenant domain as the default tenant for federated users
                    String tenantDomain = context.getTenantDomain();
                    context.getSubject().setTenantDomain(tenantDomain);
                }

                try {
                    // Check if the user id is available for the user. If the user id is not available or cannot be
                    // resolved, UserIdNotFoundException is thrown.
                    String userId = context.getSubject().getUserId();
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("User id is available for user: " + userId);
                    }
                } catch (UserIdNotFoundException e) {
                    String tenantDomain = context.getSubject().getTenantDomain();
                    int tenantId = IdentityTenantUtil.getTenantId(tenantDomain);
                    String authenticatedSubjectIdentifier = context.getSubject().getAuthenticatedSubjectIdentifier();
                    String federatedIdPName = context.getSubject().getFederatedIdPName();

                    try {
                        int idpId = UserSessionStore.getInstance().getIdPId(federatedIdPName, tenantId);
                        String userId = UserSessionStore.getInstance()
                                .getFederatedUserId(authenticatedSubjectIdentifier, tenantId, idpId);
                        try {
                            if (userId == null) {
                                userId = UUID.randomUUID().toString();
                                UserSessionStore.getInstance()
                                        .storeUserData(userId, authenticatedSubjectIdentifier, tenantId, idpId);
                            }
                        } catch (DuplicatedAuthUserException e1) {
                            String msg = "User authenticated is already persisted. Username: "
                                    + authenticatedSubjectIdentifier + " Tenant Domain:" + tenantDomain
                                    + " IdP: " + federatedIdPName;
                            LOG.warn(msg);
                            if (LOG.isDebugEnabled()) {
                                LOG.debug(msg, e1);
                            }
                            // Since duplicate entry was found, let's try to get the ID again.
                            userId = UserSessionStore.getInstance()
                                    .getFederatedUserId(authenticatedSubjectIdentifier, tenantId, idpId);
                        }
                        context.getSubject().setUserId(userId);
                    } catch (UserSessionException e2) {
                        LOG.error("Error while resolving the user id for federated user.", e2);
                    }
                }
            }

            AuthenticatedIdPData authenticatedIdPData = getAuthenticatedIdPData(context, idpName);

            // store authenticated user
            AuthenticatedUser authenticatedUser = context.getSubject();
            stepConfig.setAuthenticatedUser(authenticatedUser);
            authenticatedIdPData.setUser(authenticatedUser);

            authenticatorConfig.setAuthenticatorStateInfo(context.getStateInfo());
            stepConfig.setAuthenticatedAutenticator(authenticatorConfig);

            // store authenticated idp
            stepConfig.setAuthenticatedIdP(idpName);
            authenticatedIdPData.setIdpName(idpName);

            // This fix needs to be generalized and improved for non organization login flows as well.
            if (isLoggedInWithOrganizationLogin(authenticatorConfig)) {
                handleDuplicateOrganizationAuthenticators(authenticatedIdPData, authenticatedUser, authenticatorConfig);
            }

            authenticatedIdPData.addAuthenticator(authenticatorConfig);
            //add authenticated idp data to the session wise map
            context.getCurrentAuthenticatedIdPs().put(idpName, authenticatedIdPData);

            // Add SAML federated idp session index into the authentication step history.
            String idpSessionIndex = null;
            String parameterName = FEDERATED_IDP_SESSION_ID + idpName;
            AuthHistory authHistory = new AuthHistory(authenticator.getName(), idpName);

            if (context.getParameters() != null && context.getParameters().containsKey(parameterName)) {
                Object idpSessionIndexParamValue = context.getParameter(parameterName);
                if (idpSessionIndexParamValue != null) {
                    idpSessionIndex = idpSessionIndexParamValue.toString();
                }
            }
            if (StringUtils.isNotBlank(context.getCurrentAuthenticator()) && StringUtils.isNotBlank(idpSessionIndex)) {
                authHistory.setIdpSessionIndex(idpSessionIndex);
                authHistory.setRequestType(context.getRequestType());
            }
            Serializable startTime =
                    context.getAnalyticsData(FrameworkConstants.AnalyticsData.CURRENT_AUTHENTICATOR_START_TIME);
            if (startTime instanceof Long) {
                authHistory.setDuration((long) startTime - System.currentTimeMillis());
            }
            authHistory.setSuccess(true);
            context.addAuthenticationStepHistory(authHistory);

            if (!LoggerUtils.isEnableV2AuditLogs()) {
                String initiator = null;
                if (stepConfig.getAuthenticatedUser() != null) {
                    initiator = stepConfig.getAuthenticatedUser().toFullQualifiedUsername();
                    if (LoggerUtils.isLogMaskingEnable) {
                        initiator = LoggerUtils.getMaskedContent(initiator);
                    }
                }
                String data = "Step: " + stepConfig.getOrder() + ", IDP: " + stepConfig.getAuthenticatedIdP() +
                        ", Authenticator:" + stepConfig.getAuthenticatedAutenticator().getName();

                audit.info(String.format(AUDIT_MESSAGE, initiator, "Authenticate", "ApplicationAuthenticationFramework",
                        data, SUCCESS));
            }
            if (LoggerUtils.isDiagnosticLogsEnabled()) {
                DiagnosticLog.DiagnosticLogBuilder diagLogBuilder = new DiagnosticLog.DiagnosticLogBuilder(
                        FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                        FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_STEP);
                diagLogBuilder.inputParam(FrameworkConstants.LogConstants.STEP, stepConfig.getOrder())
                        .inputParams(getContextParamsForDiagnosticLogs(context, authenticatorConfig,
                                stepConfig))
                        .inputParam(FrameworkConstants.LogConstants.IDP, stepConfig.getAuthenticatedIdP())
                        .resultStatus(DiagnosticLog.ResultStatus.SUCCESS)
                        .resultMessage("Authentication success for step: " + stepConfig.getOrder());
                LoggerUtils.triggerDiagnosticLogEvent(diagLogBuilder);
            }
        } catch (InvalidCredentialsException e) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("A login attempt was failed due to invalid credentials", e);
            }
            if (LoggerUtils.isDiagnosticLogsEnabled()) {
                DiagnosticLog.DiagnosticLogBuilder diagLogBuilder = new DiagnosticLog.DiagnosticLogBuilder(
                        FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                        FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_STEP);
                diagLogBuilder.inputParams(getContextParamsForDiagnosticLogs(context, authenticatorConfig,
                        stepConfig));
                Optional.ofNullable(e.getUser()).ifPresent(user -> {
                    Optional.ofNullable(user.toFullQualifiedUsername()).ifPresent(username -> {
                        diagLogBuilder.inputParam(FrameworkConstants.LogConstants.USER, LoggerUtils.isLogMaskingEnable ?
                                LoggerUtils.getMaskedContent(username) : username);
                    });
                    diagLogBuilder.inputParam(FrameworkConstants.LogConstants.USER_STORE_DOMAIN,
                            user.getUserStoreDomain());
                    diagLogBuilder.inputParam(FrameworkConstants.LogConstants.TENANT_DOMAIN, user.getTenantDomain());
                });
                diagLogBuilder.inputParam(FrameworkConstants.LogConstants.IDP, idpName)
                        .resultMessage("Authentication failed: " + e.getMessage())
                        .resultStatus(DiagnosticLog.ResultStatus.FAILED)
                        .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION);
                LoggerUtils.triggerDiagnosticLogEvent(diagLogBuilder);
            }
            if (!LoggerUtils.isEnableV2AuditLogs()) {
                String data = "Step: " + stepConfig.getOrder() + ", IDP: " + idpName + ", Authenticator:" +
                        authenticatorConfig.getName();
                String initiator = null;
                if (e.getUser() != null) {
                    initiator = e.getUser().toFullQualifiedUsername();
                } else if (context.getSubject() != null) {
                    initiator = context.getSubject().toFullQualifiedUsername();
                }
                if (LoggerUtils.isLogMaskingEnable) {
                    initiator = LoggerUtils.getMaskedContent(initiator);
                }
                audit.warn(String.format(AUDIT_MESSAGE, initiator, "Authenticate",
                        "ApplicationAuthenticationFramework", data, FAILURE));
            }

            // Populate auth initiation data for the API-based flow on retry, so the client receives
            // a consistent response with available authenticator options after a credential failure.
            handleAuthInitDataOnRetryForAPIBasedFlow(request, response, context);
            handleFailedAuthentication(request, response, context, authenticatorConfig, e.getUser());
        } catch (AuthenticationFailedException e) {
            IdentityErrorMsgContext errorContext = IdentityUtil.getIdentityErrorMsg();
            if (errorContext != null) {
                Throwable rootCause = ExceptionUtils.getRootCause(e);
                if (!IdentityCoreConstants.ADMIN_FORCED_USER_PASSWORD_RESET_VIA_OTP_ERROR_CODE
                                .equals(errorContext.getErrorCode()) &&
                        !IdentityCoreConstants.ASK_PASSWORD_SET_PASSWORD_VIA_OTP_ERROR_CODE
                                .equals(errorContext.getErrorCode()) &&
                        !(rootCause instanceof UserStoreClientException) &&
                        !IdentityCoreConstants.USER_ACCOUNT_LOCKED_ERROR_CODE.equals(errorContext.getErrorCode()) &&
                        !IdentityCoreConstants.USER_ACCOUNT_DISABLED_ERROR_CODE.equals(errorContext.getErrorCode()) &&
                        !IdentityCoreConstants.USER_ACCOUNT_NOT_CONFIRMED_ERROR_CODE.equals(
                                errorContext.getErrorCode()) &&
                        !IdentityCoreConstants.USER_EMAIL_NOT_VERIFIED_ERROR_CODE.equals(
                                errorContext.getErrorCode()) &&
                        !IdentityCoreConstants.USER_EMAIL_OTP_NOT_VERIFIED_ERROR_CODE.equals(
                                errorContext.getErrorCode())) {
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Authentication failed exception!", e);
                    }
                } else {
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Authentication failed exception!", e);
                    }
                }
            } else {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Authentication failed exception!", e);
                }
            }
            if (!LoggerUtils.isEnableV2AuditLogs()) {
                String data = "Step: " + stepConfig.getOrder() + ", IDP: " + idpName + ", Authenticator:" +
                        authenticatorConfig.getName();
                String initiator = null;
                if (e.getUser() != null) {
                    initiator = e.getUser().toFullQualifiedUsername();
                } else if (context.getSubject() != null) {
                    initiator = context.getSubject().toFullQualifiedUsername();
                }
                if (LoggerUtils.isLogMaskingEnable) {
                    initiator = LoggerUtils.getMaskedContent(initiator);
                }
                audit.warn(String.format(AUDIT_MESSAGE, initiator,
                        "Authenticate", "ApplicationAuthenticationFramework", data, FAILURE));
            }

            if (LoggerUtils.isDiagnosticLogsEnabled()) {
                DiagnosticLog.DiagnosticLogBuilder diagLogBuilder = new DiagnosticLog.DiagnosticLogBuilder(
                        FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                        FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_STEP);
                diagLogBuilder.inputParams(getContextParamsForDiagnosticLogs(context, authenticatorConfig,
                        stepConfig))
                        .inputParam(FrameworkConstants.LogConstants.IDP, idpName)
                        .resultStatus(DiagnosticLog.ResultStatus.FAILED)
                        .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION);
                if (e.getUser() != null) {
                    diagLogBuilder.inputParam(LogConstants.InputKeys.USER, LoggerUtils.isLogMaskingEnable ?
                            LoggerUtils.getMaskedContent(e.getUser().toFullQualifiedUsername()) :
                            e.getUser().toFullQualifiedUsername());
                }
                String errorMessage = e.getMessage();
                if (context.getLastAuthenticatedUser() != null) {
                    String userName = context.getLastAuthenticatedUser().getUserName();
                    errorMessage = LoggerUtils.getSanitizedErrorMessage(errorMessage, userName);
                }
                diagLogBuilder.resultMessage("Authentication failed exception: " + errorMessage);
                LoggerUtils.triggerDiagnosticLogEvent(diagLogBuilder);
            }

            // Populate auth initiation data for the API-based flow on retry, so the client receives
            // a consistent response with available authenticator options after an authentication failure.
            handleAuthInitDataOnRetryForAPIBasedFlow(request, response, context);
            handleFailedAuthentication(request, response, context, authenticatorConfig, e.getUser());
        } catch (LogoutFailedException e) {
            throw new FrameworkException(e.getMessage(), e);
        }

        stepConfig.setCompleted(true);
    }

    private Map<String, Object> getContextParamsForDiagnosticLogs(AuthenticationContext context,
                                                                  AuthenticatorConfig authenticatorConfig,
                                                                  StepConfig stepConfig) {

        Map<String, Object> params = new HashMap<>();
        params.put(FrameworkConstants.LogConstants.STEP, stepConfig.getOrder());
        // Adding application related details to diagnostic log.
        FrameworkUtils.getApplicationResourceId(context).ifPresent(applicationId -> params.put(
                LogConstants.InputKeys.APPLICATION_ID, applicationId));
        FrameworkUtils.getApplicationName(context).ifPresent(applicationName -> params.put(
                LogConstants.InputKeys.APPLICATION_NAME, applicationName));
        params.put(FrameworkConstants.LogConstants.TENANT_DOMAIN, context.getTenantDomain());
        params.put(FrameworkConstants.LogConstants.AUTHENTICATOR_NAME, authenticatorConfig.getName());
        return params;
    }

    protected void handleFailedAuthentication(HttpServletRequest request,
                                              HttpServletResponse response,
                                              AuthenticationContext context,
                                              AuthenticatorConfig authenticatorConfig,
                                              User user) {
        context.setRequestAuthenticated(false);
        request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus.FAIL_COMPLETED);
    }

    @Deprecated
    protected void populateStepConfigWithAuthenticationDetails(StepConfig stepConfig,
                                                               AuthenticatedIdPData authenticatedIdPData) {

        stepConfig.setAuthenticatedUser(authenticatedIdPData.getUser());
        stepConfig.setAuthenticatedIdP(authenticatedIdPData.getIdpName());
        stepConfig.setAuthenticatedAutenticator(authenticatedIdPData.getAuthenticator());
    }

    protected void populateStepConfigWithAuthenticationDetails(StepConfig stepConfig, AuthenticatedIdPData
            authenticatedIdPData, AuthenticatorConfig authenticatedStepIdp) {

        stepConfig.setAuthenticatedUser(authenticatedIdPData.getUser());
        stepConfig.setAuthenticatedIdP(authenticatedIdPData.getIdpName());
        stepConfig.setAuthenticatedAutenticator(authenticatedStepIdp);
    }

    /**
     * Returns the {@link AuthenticatedIdPData} for the given IDP name if it is in the current authenticated IDPs.
     * If the {@link AuthenticatedIdPData} is not available in the current authenticate IDPs, tries the previous ones.
     * If both checks are false, returns a newly created {@link AuthenticatedIdPData}
     *
     * @param context
     * @param idpName
     * @return
     */
    private AuthenticatedIdPData getAuthenticatedIdPData(AuthenticationContext context, String idpName) {

        AuthenticatedIdPData authenticatedIdPData = null;

        if (context.getCurrentAuthenticatedIdPs() != null && context.getCurrentAuthenticatedIdPs().get(idpName)
                != null) {

            authenticatedIdPData = context.getCurrentAuthenticatedIdPs().get(idpName);

            if (LOG.isDebugEnabled()) {
                LOG.debug(String.format("Authenticated IDP data of the IDP '%s' " +
                        "could be found in current authenticated IDPs", idpName));
            }
        } else {

            if (LOG.isDebugEnabled()) {
                LOG.debug(String.format("Authenticated IDP data of the IDP '%s' " +
                        "couldn't be found in current authenticate IDPs. Trying previous authenticated IDPs", idpName));
            }

            if (context.getPreviousAuthenticatedIdPs() != null &&
                    context.getPreviousAuthenticatedIdPs().get(idpName) != null) {

                authenticatedIdPData = context.getPreviousAuthenticatedIdPs().get(idpName);

                if (LOG.isDebugEnabled()) {
                    LOG.debug(String.format("Authenticated IDP data of the IDP '%s' " +
                            "could be found in previous authenticated IDPs", idpName));
                }
            } else {

                if (LOG.isDebugEnabled()) {
                    LOG.debug(String.format("Authenticated IDP data for the IDP '%s' " +
                            "couldn't be found in previous authenticate IDPs as well. " +
                            "Using a fresh AuthenticatedIdPData object", idpName));
                }

                authenticatedIdPData = new AuthenticatedIdPData();
            }
        }

        return authenticatedIdPData;
    }

    protected String getRedirectUrl(HttpServletRequest request, HttpServletResponse response, AuthenticationContext
            context, String authenticatorNames, String showAuthFailureReason, String retryParam, String loginPage)
            throws IOException, URISyntaxException {

        IdentityErrorMsgContext errorContext = IdentityUtil.getIdentityErrorMsg();
        IdentityUtil.clearIdentityErrorMsg();

        retryParam = handleIdentifierFirstLogin(context, retryParam);
        String otp = (String) context.getProperty(FrameworkConstants.PASSWORD_PROPERTY);
        context.getProperties().remove(FrameworkConstants.PASSWORD_PROPERTY);
        String username = request.getParameter(USERNAME);

        // If recaptcha is enabled and the Basic Authenticator is in the authenticator list for this page, the recaptcha
        // params set by the Basic Authenticator need to be added to new URL generated for the multi option page.
        // Currently, there is no method to check whether recaptcha has been enabled without manually reading the
        // captcha-config.properties file. Hence, this fragment is always executed without the check, but will not
        // alter the final URL if recaptcha is not enabled. This filters out the recaptcha params from the redirect
        // URL previously set by an authenticator and generates a query string to be appended to the new redirect URL.
        StringBuilder reCaptchaParamString = new StringBuilder("");
        StringBuilder errorParamString = new StringBuilder("");
        List<NameValuePair> errorContextParams = new ArrayList<>();
        String basicAuthRedirectUrl = ((CommonAuthResponseWrapper) response).getRedirectURL();
        if (StringUtils.isNotBlank(basicAuthRedirectUrl)) {
            List<NameValuePair> queryParameters = new URIBuilder(basicAuthRedirectUrl).getQueryParams();
            List<NameValuePair> reCaptchaParameters = queryParameters.stream().filter(param ->
                    FrameworkConstants.RECAPTCHA_API_PARAM.equals(param.getName()) ||
                            FrameworkConstants.RECAPTCHA_KEY_PARAM.equals(param.getName()) ||
                            FrameworkConstants.RECAPTCHA_PARAM.equals(param.getName()) ||
                            FrameworkConstants.RECAPTCHA_RESEND_CONFIRMATION_PARAM.equals(param.getName())
            )
                    .collect(Collectors.toList());
            for (NameValuePair reCaptchaParam : reCaptchaParameters) {
                reCaptchaParamString.append("&").append(reCaptchaParam.getName()).append("=")
                        .append(reCaptchaParam.getValue());
            }

            if (errorContext == null) {
                 errorContextParams.addAll(queryParameters.stream()
                        .filter(param -> FrameworkConstants.ERROR_CODE.equals(param.getName()) ||
                                FrameworkConstants.LOCK_REASON.equals(param.getName()) ||
                                FrameworkConstants.REMAINING_ATTEMPTS.equals(param.getName()) ||
                                FrameworkConstants.FAILED_USERNAME.equals(param.getName()))
                        .collect(Collectors.toList()));
                if (!errorContextParams.isEmpty()) {
                    for (NameValuePair errorParams : errorContextParams) {
                        errorParamString.append("&").append(errorParams.getName()).append("=")
                                .append(errorParams.getValue());
                    }
                }
            }
        }
        if (StringUtils.isBlank(reCaptchaParamString.toString())) {
            String captchaParamStringFromContext = (String) context.getProperty(
                    FrameworkConstants.CAPTCHA_PARAM_STRING);
            if (StringUtils.isNotBlank(captchaParamStringFromContext)) {
                reCaptchaParamString.append(captchaParamStringFromContext);
                context.removeProperty(FrameworkConstants.CAPTCHA_PARAM_STRING);
            }
        }

        Map<String, String> parameterMap = getAuthenticatorConfig().getParameterMap();
        String maskUserNotExistsErrorCode = null;
        if (MapUtils.isNotEmpty(parameterMap)) {
            if (Boolean.parseBoolean(showAuthFailureReason)) {
                maskUserNotExistsErrorCode =
                        parameterMap.get(FrameworkConstants.MASK_USER_NOT_EXISTS_ERROR_CODE_CONFIG);
            }
        }

        if (showAuthFailureReason != null && "true".equals(showAuthFailureReason)) {
            if (errorContext != null) {
                String errorCode = errorContext.getErrorCode();
                if (Boolean.parseBoolean(maskUserNotExistsErrorCode) &&
                        StringUtils.contains(errorCode, UserCoreConstants.ErrorCode.USER_DOES_NOT_EXIST)) {
                    errorCode = UserCoreConstants.ErrorCode.INVALID_CREDENTIAL;

                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Masking user not found error code: " +
                                UserCoreConstants.ErrorCode.USER_DOES_NOT_EXIST + " with error code: " +
                                errorCode);
                    }
                }
                String reason = null;
                if (errorCode.contains(":")) {
                    String[] errorCodeReason = errorCode.split(":", 2);
                    if (errorCodeReason.length > 1) {
                        errorCode = errorCodeReason[0];
                        reason = errorCodeReason[1];
                    }
                }
                int remainingAttempts = errorContext.getMaximumLoginAttempts() - errorContext.getFailedLoginAttempts();

                if (LOG.isDebugEnabled()) {
                    String debugString = "Identity error message context is not null. Error details are as follows." +
                            "errorCode : " + errorCode + "\n" +
                            "username : " + username + "\n" +
                            "remainingAttempts : " + remainingAttempts;
                    LOG.debug(debugString);
                }

                if (UserCoreConstants.ErrorCode.INVALID_CREDENTIAL.equals(errorCode)) {
                    retryParam = String.format("%s&errorCode=%s&remainingAttempts=%d", retryParam, errorCode,
                            remainingAttempts);
                    if (username != null) {
                        retryParam = String.format("%s&failedUsername=%s", retryParam, URLEncoder.encode(username,
                                "UTF-8"));
                    }
                    return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams()))
                            + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                            reCaptchaParamString.toString();
                } else if (UserCoreConstants.ErrorCode.USER_IS_LOCKED.equals(errorCode)) {
                    String redirectURL;
                    String baseURL;
                    if (isRedirectionToRetryPageOnAccountLock(context)) {
                        // Redirect to the retry page.
                        baseURL = ConfigurationFacade.getInstance().getAuthenticationEndpointRetryURL();
                    } else {
                        baseURL = loginPage;
                    }
                    // Construct retryParam with auth failure message for API based auth flows if user is locked.
                    retryParam = updateRetryParamForAPIBasedAuthFlows(retryParam, request);
                    redirectURL = response.encodeRedirectURL(baseURL
                            + ("?" + context.getContextIdIncludedQueryParams()))
                            + String.format(
                            "&errorCode=%s&authenticators=%s",
                            errorCode, URLEncoder.encode(authenticatorNames, "UTF-8"))
                            + retryParam + reCaptchaParamString;
                    if (remainingAttempts == 0) {
                        redirectURL = String.format("%s&remainingAttempts=0", redirectURL);
                    }
                    if (!StringUtils.isBlank(reason)) {
                        redirectURL = String.format("%s&lockedReason=%s", redirectURL, reason);
                    }
                    if (username != null) {
                        redirectURL = String.format("%s&failedUsername=%s", redirectURL, URLEncoder.encode(username,
                                "UTF-8"));
                    }
                    return redirectURL;
                } else if (IdentityCoreConstants.USER_ACCOUNT_NOT_CONFIRMED_ERROR_CODE.equals(errorCode)) {
                    retryParam = "&authFailure=true&authFailureMsg=account.confirmation.pending";
                    Object domain = IdentityUtil.threadLocalProperties.get().get(RE_CAPTCHA_USER_DOMAIN);
                    if (domain != null) {
                        username = IdentityUtil.addDomainToName(username, domain.toString());
                    }
                    retryParam = String.format("%s&errorCode=%s", retryParam, errorCode);
                    if (username != null) {
                        retryParam = String.format("%s&failedUsername=%s", retryParam, URLEncoder.encode(username,
                                "UTF-8"));
                    }
                    return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams()))
                            + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                            reCaptchaParamString.toString();
                } else if (IdentityCoreConstants.USER_EMAIL_NOT_VERIFIED_ERROR_CODE.equals(errorCode)
                            || IdentityCoreConstants.USER_EMAIL_OTP_NOT_VERIFIED_ERROR_CODE.equals(errorCode)) {
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Redirecting to login page with email verification pending message for error: "
                                + errorCode);
                    }
                    retryParam = "&authFailure=true&authFailureMsg=email.verification.pending";
                    if (IdentityCoreConstants.USER_EMAIL_OTP_NOT_VERIFIED_ERROR_CODE.equals(errorCode)) {
                        retryParam = "&authFailure=true&authFailureMsg=email.otp.verification.pending";
                    }
                    Object domain = IdentityUtil.threadLocalProperties.get().get(RE_CAPTCHA_USER_DOMAIN);
                    if (domain != null) {
                        username = IdentityUtil.addDomainToName(username, domain.toString());
                    }
                    retryParam = String.format("%s&errorCode=%s", retryParam, errorCode);
                    if (username != null) {
                        retryParam = String.format("%s&failedUsername=%s", retryParam, URLEncoder.encode(username,
                                "UTF-8"));
                    }
                    return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams()))
                            + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                            reCaptchaParamString;
                } else if (IdentityCoreConstants.USER_INVALID_CREDENTIALS.equals(errorCode)) {
                    retryParam = "&authFailure=true&authFailureMsg=login.fail.message";
                    Object domain = IdentityUtil.threadLocalProperties.get().get(RE_CAPTCHA_USER_DOMAIN);
                    if (domain != null) {
                        username = IdentityUtil.addDomainToName(username, domain.toString());
                    }
                    retryParam = retryParam + "&errorCode=" + errorCode;
                    if (username != null) {
                        retryParam = String.format("%s&failedUsername=%s", retryParam, URLEncoder.encode(username,
                                "UTF-8"));
                    }
                    return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams()))
                            + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                            reCaptchaParamString.toString();
                } else if (IdentityCoreConstants.ADMIN_FORCED_USER_PASSWORD_RESET_VIA_OTP_ERROR_CODE
                        .equals(errorCode)) {
                    return getRedirectURLForcedPasswordResetOTP(request, response, context, authenticatorNames,
                            loginPage, otp, reCaptchaParamString, null);
                } else if (IdentityCoreConstants.ASK_PASSWORD_SET_PASSWORD_VIA_OTP_ERROR_CODE
                        .equals(errorCode)) {
                    LOG.debug("Redirecting to forced password reset page for ASK_PASSWORD_SET_PASSWORD_VIA_OTP " +
                            "error.");
                    String recoveryEndpoint = resolveInvitedUserRegistrationEndpoint(context.getTenantDomain());
                    return getRedirectURLForcedPasswordResetOTP(request, response, context, authenticatorNames,
                            loginPage, otp, reCaptchaParamString, recoveryEndpoint);
                } else {
                    if (StringUtils.isNotBlank(retryParam) && StringUtils.isNotBlank(reason)) {
                        retryParam = "&authFailure=true&authFailureMsg=" + URLEncoder.encode(reason, "UTF-8");
                    }
                    retryParam = retryParam + "&errorCode=" + errorCode;
                    if (username != null) {
                        retryParam = String.format("%s&failedUsername=%s", retryParam, URLEncoder.encode(username,
                                "UTF-8"));
                    }
                    return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams()))
                            + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                            reCaptchaParamString.toString();
                }
            } else {
                if (errorContextParams.stream().anyMatch(nameValuePair ->
                        FrameworkConstants.ERROR_CODE.equals(nameValuePair.getName()) &&
                                UserCoreConstants.ErrorCode.USER_IS_LOCKED.equals(nameValuePair.getValue()))) {
                    if (isRedirectionToRetryPageOnAccountLock(context)) {
                        String retryPage = ConfigurationFacade.getInstance().getAuthenticationEndpointRetryURL();
                        return response.encodeRedirectURL(retryPage
                                + ("?" + context.getContextIdIncludedQueryParams()))
                                + errorParamString;
                    }
                    // Construct retryParam with auth failure message for API based auth flows if user is locked.
                    retryParam = updateRetryParamForAPIBasedAuthFlows(retryParam, request);
                }
                return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams())) +
                        "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                        reCaptchaParamString.toString() + errorParamString;
            }
        } else {
            String errorCode = errorContext != null ? errorContext.getErrorCode() : null;
            if (UserCoreConstants.ErrorCode.USER_IS_LOCKED.equals(errorCode)) {
                String redirectURL;
                redirectURL = response.encodeRedirectURL(loginPage + ("?"
                        + context.getContextIdIncludedQueryParams()))
                        + "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8")
                        + retryParam + reCaptchaParamString.toString();
                if (username != null) {
                    redirectURL = String.format("%s&failedUsername=%s", redirectURL, URLEncoder.encode(username,
                            "UTF-8"));
                }
                return redirectURL;

            } else if (IdentityCoreConstants.ADMIN_FORCED_USER_PASSWORD_RESET_VIA_OTP_ERROR_CODE.equals(errorCode)) {
                return getRedirectURLForcedPasswordResetOTP(request, response, context, authenticatorNames,
                        loginPage, otp, reCaptchaParamString, null);
            } else if (IdentityCoreConstants.ASK_PASSWORD_SET_PASSWORD_VIA_OTP_ERROR_CODE.equals(errorCode)) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Redirecting to forced password reset page for ASK_PASSWORD_SET_PASSWORD_VIA_OTP error.");
                }
                String recoveryEndpoint = resolveInvitedUserRegistrationEndpoint(context.getTenantDomain());
                return getRedirectURLForcedPasswordResetOTP(request, response, context, authenticatorNames,
                        loginPage, otp, reCaptchaParamString, recoveryEndpoint);
            } else {
                return response.encodeRedirectURL(loginPage + ("?" + context.getContextIdIncludedQueryParams())) +
                        "&authenticators=" + URLEncoder.encode(authenticatorNames, "UTF-8") + retryParam +
                        reCaptchaParamString.toString();
            }
        }
    }

    protected String handleIdentifierFirstLogin(AuthenticationContext context, String retryParam) {

        Map<String, String> runtimeParams = context
                .getAuthenticatorParams(FrameworkConstants.JSAttributes.JS_COMMON_OPTIONS);
        String promptType = null;
        String usernameFromContext = null;
        if (runtimeParams != null) {
            usernameFromContext = runtimeParams.get(FrameworkConstants.JSAttributes.JS_OPTIONS_USERNAME);
            if (usernameFromContext != null) {
                promptType = FrameworkConstants.INPUT_TYPE_IDENTIFIER_FIRST;
            }
        }

        if (promptType != null) {
            retryParam += "&" + FrameworkConstants.RequestParams.INPUT_TYPE + "=" + promptType;
            context.addEndpointParam("username", usernameFromContext);
        }
        return retryParam;
    }

    protected AuthenticatorConfig getAuthenticatorConfig() {
        AuthenticatorConfig authConfig = FileBasedConfigurationBuilder.getInstance().getAuthenticatorBean
                (FrameworkConstants.BASIC_AUTHENTICATOR_CLASS);
        if (authConfig == null) {
            authConfig = new AuthenticatorConfig();
            authConfig.setParameterMap(new HashMap());
        }
        return authConfig;
    }

    /**
     * Check whether the user should be redirected to the retry.jsp page when the user's account is locked.
     * This decision is taken based on three configuration options, redirectToMultiOptionPageOnFailure,
     showAuthFailureReasonOnLoginPage and redirectToRetryPageOnAccountLock.
     *
     * @param context  Authentication context.
     * @return boolean Whether the user should be directed to retry.jsp page or not.
     */
    protected boolean isRedirectionToRetryPageOnAccountLock(AuthenticationContext context) {

        boolean sendToMultiOptionPage = context.isSendToMultiOptionPage();
        if (sendToMultiOptionPage) {
            return false;
        }
        Map<String, String> parameterMap = getAuthenticatorConfig().getParameterMap();
        if (MapUtils.isNotEmpty(parameterMap)) {
            String showAuthFailureReasonOnLoginPage =
                    parameterMap.get(FrameworkConstants.SHOW_AUTH_FAILURE_REASON_ON_LOGIN_PAGE_CONF);
            if (Boolean.parseBoolean(showAuthFailureReasonOnLoginPage)) {
                return false;
            }
            String redirectToRetryPageOnAccountLock =
                    parameterMap.get(FrameworkConstants.REDIRECT_TO_RETRY_PAGE_ON_ACCOUNT_LOCK_CONF);
            return Boolean.parseBoolean(redirectToRetryPageOnAccountLock);
        }
        return false;
    }

    private String getRedirectURLForcedPasswordResetOTP(HttpServletRequest request, HttpServletResponse response,
                                                        AuthenticationContext context, String authenticatorNames,
                                                        String loginPage, String otp,
                                                        StringBuilder reCaptchaParamString, String recoveryPage)
            throws IOException {

        String username = request.getParameter("username");
        // Setting callback so that the user is prompted to log in after a password reset.
        String callback;
        try {
            callback = ServiceURLBuilder.create().addPath(loginPage).build().getAbsolutePublicURL();
        } catch (URLBuilderException e) {
            throw new IdentityRuntimeException(
                    "Error while building callback url for context: " + loginPage, e);
        }

        callback = callback + ("?" + context.getContextIdIncludedQueryParams())
                + "&authenticators=" + authenticatorNames;

        if (recoveryPage == null) {
            recoveryPage = FrameworkConstants.DefaultUrlContexts.ACCOUNT_RECOVERY_CONFIRM_RECOVERY_ENDPOINT + "?";
        }
        if (username == null) {
            return response.encodeRedirectURL((recoveryPage + context.getContextIdIncludedQueryParams()))
                    + "&confirmation=" + otp + "&callback=" + URLEncoder.encode(callback, "UTF-8")
                    + reCaptchaParamString.toString();
        }
        return response.encodeRedirectURL((recoveryPage + context.getContextIdIncludedQueryParams()))
                + "&username=" + URLEncoder.encode(username, "UTF-8") + "&confirmation=" + otp
                + "&callback=" + URLEncoder.encode(callback, "UTF-8") + reCaptchaParamString.toString();
    }

    /**
     * Check whether the user is logged in with organization login.
     *
     * @param authenticatorConfig Authenticator config.
     * @return Whether the authenticator is organization login or not.
     */
    private boolean isLoggedInWithOrganizationLogin(AuthenticatorConfig authenticatorConfig) {

        if (authenticatorConfig == null) {
            return false;
        }
        return FrameworkConstants.ORGANIZATION_AUTHENTICATOR.equals(authenticatorConfig.getName());
    }

    /**
     * Set the logged in organization id in the request as an attribute.
     *
     * @param authenticatedIdPData Authenticated IDP data.
     * @param request              HTTP servlet request.
     */
    private void setLoggedInOrgIdInRequest(AuthenticatedIdPData authenticatedIdPData, HttpServletRequest request) {

        AuthenticatedUser authenticatedUser = authenticatedIdPData.getUser();
        Map<ClaimMapping, String> userAttributes = authenticatedUser.getUserAttributes();
        // First check for org_id claim as it is the standard claim to be used for organization login.
        for (Map.Entry<ClaimMapping, String> entry : userAttributes.entrySet()) {
            ClaimMapping claimMapping = entry.getKey();
            if (FrameworkConstants.ORG_ID_CLAIM.equals(claimMapping.getLocalClaim().getClaimUri())) {
                String organizationId = entry.getValue();
                if (StringUtils.isNotBlank(organizationId)) {
                    request.setAttribute(FrameworkConstants.ORG_ID_PARAMETER, organizationId);
                }
                return;
            }
        }
        // Check for user_organization claim as a fallback if org_id claim is not present.
        for (Map.Entry<ClaimMapping, String> entry : userAttributes.entrySet()) {
            ClaimMapping claimMapping = entry.getKey();
            if (FrameworkConstants.USER_ORGANIZATION_CLAIM.equals(claimMapping.getLocalClaim().getClaimUri())) {
                String organizationId = entry.getValue();
                if (StringUtils.isNotBlank(organizationId)) {
                    request.setAttribute(FrameworkConstants.ORG_ID_PARAMETER, organizationId);
                }
                return;
            }
        }
    }

    /**
     * Resolve user resident organization for the users authenticated via the B2B organization login authenticator.
     * The resolution is done in the following priority order:
     * 1. {@link FrameworkConstants#USER_ORG_CLAIM} claim.
     * 2. {@link FrameworkConstants#ORG_ID_CLAIM} claim.
     * 3. {@link FrameworkConstants#USER_ORGANIZATION_CLAIM} claim.
     *
     * @param authenticatedUser The authenticated user.
     * @return The organization where the user's identity is managed.
     * @throws FrameworkException If the user resident organization could not be resolved.
     */
    private String resolveUserResidentOrganization(AuthenticatedUser authenticatedUser) throws FrameworkException {

        if (MapUtils.isNotEmpty(authenticatedUser.getUserAttributes())) {
            String orgIdValue = null;
            String userOrganizationValue = null;
            for (Map.Entry<ClaimMapping, String> userAttribute : authenticatedUser.getUserAttributes().entrySet()) {
                String claimUri = userAttribute.getKey().getLocalClaim().getClaimUri();
                // user_org has the highest priority.
                if (FrameworkConstants.USER_ORG_CLAIM.equals(claimUri)) {
                    return userAttribute.getValue();
                }
                if (FrameworkConstants.ORG_ID_CLAIM.equals(claimUri)) {
                    orgIdValue = userAttribute.getValue();
                } else if (FrameworkConstants.USER_ORGANIZATION_CLAIM.equals(claimUri)) {
                    userOrganizationValue = userAttribute.getValue();
                }
            }
            if (orgIdValue != null) {
                return orgIdValue;
            }
            if (userOrganizationValue != null) {
                return userOrganizationValue;
            }
        }

        throw new FrameworkException("User resident organization could not be found.");
    }

    private String resolveUserAccessingOrganization(AuthenticatedUser authenticatedUser) {

        if (authenticatedUser.getUserAttributes() != null) {
            for (Map.Entry<ClaimMapping, String> userAttributes : authenticatedUser.getUserAttributes().entrySet()) {
                if (FrameworkConstants.ORG_ID_CLAIM.equals(userAttributes.getKey().getLocalClaim().getClaimUri())) {
                    return userAttributes.getValue();
                }
            }
        }

        return null;
    }

    private void handleAPIBasedAuthenticationData(HttpServletRequest request, ApplicationAuthenticator authenticator,
                                                  AuthenticationContext context) throws AuthenticationFailedException {

        if (FrameworkUtils.isAPIBasedAuthenticationFlow(request)
                && authenticator.isAPIBasedAuthenticationSupported()) {
            authenticator.getAuthInitiationData(context).ifPresent(authInitiationData -> {
                List<AuthenticatorData> authInitiationDataList =
                        (List<AuthenticatorData>) request
                                .getAttribute(AuthServiceConstants.AUTH_SERVICE_AUTH_INITIATION_DATA);
                if (authInitiationDataList == null) {
                    authInitiationDataList = new ArrayList<>();
                    request.setAttribute(AuthServiceConstants.AUTH_SERVICE_AUTH_INITIATION_DATA,
                            authInitiationDataList);
                }
                authInitiationDataList.add(authInitiationData);
            });
        }
    }

    private static Map<String, String> getAuthenticatorPropertyMap(ApplicationAuthenticator authenticator,
                                                                   AuthenticationContext context) {

        if (authenticator instanceof LocalApplicationAuthenticator &&
                AuthenticatorPropertyConstants.DefinedByType.USER.equals(authenticator.getDefinedByType())) {
            return getAuthenticatorPropertyMapForUserDefinedLocalAuthenticators(
                    authenticator.getName(), context.getTenantDomain());
        }

        return FrameworkUtils.getAuthenticatorPropertyMapFromIdP(
                context.getExternalIdP(), authenticator.getName());
    }

    private static Map<String, String> getAuthenticatorPropertyMapForUserDefinedLocalAuthenticators(
            String name, String tenantDomain) {

        Map<String, String> propertyMap = new HashMap<>();
        try {
            LocalAuthenticatorConfig authenticatorConfig = ApplicationAuthenticatorService.getInstance()
                    .getUserDefinedLocalAuthenticator(name, tenantDomain);
            for (Property property : authenticatorConfig.getProperties()) {
                propertyMap.put(property.getName(), property.getValue());
            }
        } catch (AuthenticatorMgtException e) {
            LOG.error(String.format("Error while resolving the user defined local authenticator properties:%s",
                    name), e);
        }
        return propertyMap;
    }

    /**
     * Handle duplicate organization authenticators in the authenticated IDP data.
     * If an authenticator with the same organization ID already exists, it will be removed.
     * The new authenticator will have the organization ID set in its parameter map.
     *
     * @param authenticatedIdPData   Authenticated IDP data.
     * @param authenticatedUser      Authenticated user.
     * @param authenticatorConfig    Authenticator config.
     */
    private void handleDuplicateOrganizationAuthenticators(AuthenticatedIdPData authenticatedIdPData,
                                                           AuthenticatedUser authenticatedUser,
                                                           AuthenticatorConfig authenticatorConfig) {

        String orgId = authenticatedUser.getUserResidentOrganization();
        List<AuthenticatorConfig> authenticators = authenticatedIdPData.getAuthenticators();
        Iterator<AuthenticatorConfig> iterator = authenticators.iterator();
        while (iterator.hasNext()) {
            AuthenticatorConfig config = iterator.next();
            if (config.getParameterMap() != null && StringUtils.equals(orgId,
                    config.getParameterMap().get(FrameworkConstants.ORG_ID_PARAMETER))) {
                iterator.remove();
                authenticatedIdPData.setAuthenticators(authenticators);
                break;
            }
        }
        if (authenticatorConfig.getParameterMap() == null) {
            authenticatorConfig.setParameterMap(new HashMap<>());
        }
        authenticatorConfig.getParameterMap().put(FrameworkConstants.ORG_ID_PARAMETER, orgId);
    }

    private String resolveInvitedUserRegistrationEndpoint(String tenantDomain) {

        if (LOG.isDebugEnabled()) {
            LOG.debug("Resolving invited user registration endpoint for tenant: " + tenantDomain);
        }
        try {
            if (FlowMgtConfigUtils.getFlowConfig(Constants.FlowTypes.INVITED_USER_REGISTRATION.getType(),
                    tenantDomain).getIsEnabled()) {
                String endpoint = ServiceURLBuilder.create()
                        .addPath(FrameworkConstants.DefaultUrlContexts.ORCHESTRATED_INVITED_USER_REGISTRATION_ENDPOINT)
                        .build().getAbsolutePublicURL();
                endpoint += "?flowType=" + Constants.FlowTypes.INVITED_USER_REGISTRATION.getType() + "&";
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Invited user registration flow is enabled. Using endpoint: " + endpoint);
                }
                return endpoint;
            }
        } catch (FlowMgtServerException | URLBuilderException e) {
            LOG.warn("Error while checking the invited user registration flow status. Falling back to " +
                    "accountrecoveryendpoint/confirmrecovery.do", e);
        }
        return null;
    }

    /**
     * Orchestrates auth initiation data population on retry for API-based flows. Performs all prerequisite
     * checks, resolves the basic authenticator, and delegates the actual population. Errors are absorbed
     * here so the caller's failure handling path is never disrupted.
     *
     * @param request HTTP servlet request.
     * @param response HTTP servlet response.
     * @param context Authentication context.
     */
    private void handleAuthInitDataOnRetryForAPIBasedFlow(HttpServletRequest request, HttpServletResponse response,
                                                          AuthenticationContext context) {

        if (!Boolean.parseBoolean(IdentityUtil.getProperty(
                FrameworkConstants.INCLUDE_AUTH_INIT_DATA_ON_RETRY_IN_API_BASED_AUTH_RESPONSE))) {
            return;
        }
        if (!FrameworkUtils.isAPIBasedAuthenticationFlow(request)) {
            return;
        }
        if (IdentityUtil.getIdentityErrorMsg() == null) {
            return;
        }
        if (!context.isSendToMultiOptionPage()) {
            return;
        }
        String basicAuthName = (String) context.getProperty(MULTI_OPTION_BASIC_AUTHENTICATOR);
        if (basicAuthName == null) {
            return;
        }
        StepConfig stepConfig = context.getSequenceConfig().getStepMap().get(context.getCurrentStep());
        AuthenticatorConfig basicAuthConfig = stepConfig.getAuthenticatorList().stream()
                .filter(c -> basicAuthName.equals(c.getName()))
                .findFirst().orElse(null);
        if (basicAuthConfig == null) {
            return;
        }
        ApplicationAuthenticator authenticator = basicAuthConfig.getApplicationAuthenticator();
        // Guard against stale or tampered context values — only proceed if the resolved authenticator
        // is genuinely a basic auth mechanism.
        if (!(authenticator instanceof LocalApplicationAuthenticator) ||
                !BASIC_AUTH_MECHANISM.equalsIgnoreCase(authenticator.getAuthMechanism())) {
            return;
        }
        IdentityErrorMsgContext errorMsgContext = IdentityUtil.getIdentityErrorMsg();
        try {
            populateAuthInitDataForAPIBasedFlow(request, response, context, authenticator);
        } catch (AuthenticationFailedException | LogoutFailedException e) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Error while populating auth initiation data for API-based flow on retry.", e);
            }
        } catch (Exception e) {
            // Safety net for unexpected errors (e.g. a custom authenticator throwing an unchecked exception
            // from initiateAuthenticationRequest due to the added retry logic). Ensures this best-effort
            // enrichment never disrupts the existing authentication failure handling path.
            if (LOG.isDebugEnabled()) {
                LOG.debug("Unexpected error while populating auth initiation data for API-based flow on retry.", e);
            }
        } finally {
            // Restore the original error context so downstream failure handling is not affected.
            if (IdentityUtil.getIdentityErrorMsg() == null) {
                IdentityUtil.setIdentityErrorMsg(errorMsgContext);
            }
            context.setRetrying(true);
        }
    }

    /**
     * Invokes the basic authenticator to populate API-based authentication initiation data.
     *
     * @param request HTTP servlet request.
     * @param response HTTP servlet response.
     * @param context Authentication context.
     * @param authenticator The basic authenticator to invoke.
     * @throws AuthenticationFailedException if authenticator processing fails.
     * @throws LogoutFailedException if logout processing fails.
     */
    private void populateAuthInitDataForAPIBasedFlow(HttpServletRequest request, HttpServletResponse response,
                                                     AuthenticationContext context,
                                                     ApplicationAuthenticator authenticator)
            throws AuthenticationFailedException, LogoutFailedException {

        authenticator.process(request, response, context);
        handleAPIBasedAuthenticationData(request, authenticator, context);
    }

    /**
     * Validates if the given authenticator supports API based authentication flow.
     * Sets error details in context and returns false if validation fails.
     *
     * @param request       HTTP servlet request.
     * @param context       Authentication context.
     * @param authenticator Application authenticator to validate.
     * @return true if the authenticator supports API based authentication flow, false otherwise.
     */
    private boolean isAuthenticatorSupportedForAPIBasedFlow(HttpServletRequest request, AuthenticationContext context,
                                                      ApplicationAuthenticator authenticator) {

        if (FrameworkUtils.isAPIBasedAuthenticationFlow(request) &&
                !authenticator.isAPIBasedAuthenticationSupported()) {

            String errorCode = FrameworkConstants.ERROR_STATUS_AUTHENTICATOR_NOT_SUPPORTED;
            if (LOG.isDebugEnabled()) {
                LOG.debug("Authenticator '" + authenticator.getName() + "' does not support API based authentication.");
            }
            context.setProperty(FrameworkConstants.AUTH_ERROR_CODE, errorCode);
            context.setRequestAuthenticated(false);
            request.setAttribute(FrameworkConstants.IS_AUTH_FLOW_CONCLUDED, true);
            request.setAttribute(FrameworkConstants.RequestParams.FLOW_STATUS, AuthenticatorFlowStatus.FAIL_COMPLETED);

            AuthenticationResult authenticationResult = new AuthenticationResult();
            authenticationResult.setAuthenticated(false);
            authenticationResult.addProperty(FrameworkConstants.AUTH_ERROR_CODE,
                    context.getProperty(FrameworkConstants.AUTH_ERROR_CODE));
            request.setAttribute(FrameworkConstants.RequestAttribute.AUTH_RESULT, authenticationResult);
            return false;
        }
        return true;
    }

    private boolean isOrgDiscoverySuccessful(ApplicationAuthenticator authenticator, AuthenticatorFlowStatus status) {

        return ORGANIZATION_IDENTIFIER_HANDLER.equals(authenticator.getName()) &&
                status == AuthenticatorFlowStatus.SUCCESS_COMPLETED;
    }

    private boolean canHandleOrgDiscovery(HttpServletRequest request, AuthenticationContext context,
                                          List<AuthenticatorConfig> authConfigList) {

        return !context.isSharedAppLogin() && hasOrgDiscoveryParam(request) && authConfigList.stream()
                .anyMatch(ac -> ac.getApplicationAuthenticator() != null
                        && ORGANIZATION_IDENTIFIER_HANDLER.equals(ac.getApplicationAuthenticator().getName()));
    }

    private boolean hasOrgDiscoveryParam(HttpServletRequest request) {

        return request.getParameter(ORG_ID) != null
                || request.getParameter(ORG_HANDLE) != null
                || request.getParameter(ORG_NAME) != null
                || (request.getParameter(LOGIN_HINT) != null && request.getParameter(ORG_DISCOVERY_TYPE) != null);
    }

    private String updateRetryParamForAPIBasedAuthFlows(String retryParam, HttpServletRequest request) {

        if (FrameworkUtils.isAPIBasedAuthenticationFlow(request) && Boolean.parseBoolean(IdentityUtil.getProperty(
                FrameworkConstants.INCLUDE_AUTH_FAILURE_REASON_IN_API_BASED_AUTH_RESPONSE))) {
            // Set user account lock message for authFailureMsg if authFailure is true.
            if (!StringUtils.contains(retryParam, "authFailureMsg")) {
                if (StringUtils.contains(retryParam, "authFailure=true")) {
                    return retryParam + "&authFailureMsg=user.account.locked";
                } else {
                    return retryParam + "&authFailure=true&authFailureMsg=user.account.locked";
                }
            } else {
                return retryParam.replaceFirst("authFailureMsg=[^&]*",
                        "authFailureMsg=user.account.locked");
            }
        }
        return retryParam;
    }


    /**
     * Get an identity provider of an authenticator configuration by name.
     *
     * @param authenticatorConfig Authenticator configuration to search.
     * @param idpName             Name of the identity provider.
     * @return The matching identity provider, or null when the configuration carries none.
     */
    private IdentityProvider getIdp(AuthenticatorConfig authenticatorConfig, String idpName) {

        if (authenticatorConfig.getIdps() == null) {
            return null;
        }
        return authenticatorConfig.getIdps().get(idpName);
    }

    /**
     * Find an authenticator configuration by name.
     *
     * @param authenticatorList Authenticator configurations to search.
     * @param name              Name of the authenticator.
     * @return The matching authenticator configuration, or null.
     */
    private AuthenticatorConfig findAuthenticator(List<AuthenticatorConfig> authenticatorList, String name) {

        if (CollectionUtils.isEmpty(authenticatorList) || StringUtils.isBlank(name)) {
            return null;
        }
        return authenticatorList.stream()
                .filter(ac -> name.equalsIgnoreCase(ac.getName()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Get the step configuration the application defined, before any authentication script narrowed it.
     *
     * @param context    Authentication context.
     * @param stepConfig Configuration of the step being executed.
     * @return The step configuration held by the authentication graph, or null when there is no script.
     */
    protected StepConfig getConfiguredStep(AuthenticationContext context, StepConfig stepConfig) {

        if (context.getSequenceConfig() == null || context.getSequenceConfig().getAuthenticationGraph() == null) {
            return null;
        }
        Map<Integer, StepConfig> configuredStepMap =
                context.getSequenceConfig().getAuthenticationGraph().getStepMap();
        if (MapUtils.isEmpty(configuredStepMap)) {
            return null;
        }
        return configuredStepMap.get(stepConfig.getOrder());
    }

    /**
     * Restore an authenticator the application configured for this step, but an authentication script removed from
     * it, adding it to the live step so that the rest of the flow can resolve it.
     *
     * @param request                Request of the step being executed.
     * @param context                Authentication context.
     * @param stepConfig             Configuration of the step being executed.
     * @param requestedAuthenticator Name of the authenticator the user selected.
     * @return The restored authenticator configuration, or null when it cannot be restored.
     * @throws FrameworkException If the prerequisite evaluation fails.
     */
    protected AuthenticatorConfig restoreConfiguredAuthenticator(HttpServletRequest request,
                                                                 AuthenticationContext context,
                                                                 StepConfig stepConfig,
                                                                 String requestedAuthenticator)
            throws FrameworkException {

        if (!stepConfig.isAllAuthenticationOptionsSelectable() || StringUtils.isBlank(requestedAuthenticator)) {
            return null;
        }
        StepConfig configuredStep = getConfiguredStep(context, stepConfig);
        if (configuredStep == null) {
            return null;
        }
        AuthenticatorConfig configuredAuthenticator =
                findAuthenticator(configuredStep.getAuthenticatorList(), requestedAuthenticator);
        if (configuredAuthenticator == null) {
            if (LOG.isDebugEnabled()) {
                LOG.debug(String.format("Authenticator: %s is not configured for step: %d of application: %s.",
                        requestedAuthenticator, stepConfig.getOrder(), context.getServiceProviderName()));
            }
            return null;
        }
        // Copy, since the live step configuration is stripped when the authentication context is optimized.
        AuthenticatorConfig restoredAuthenticator = new AuthenticatorConfig(configuredAuthenticator);
        // The copy constructor does not carry the tenant domain, which the context optimizer needs.
        restoredAuthenticator.setTenantDomain(context.getTenantDomain());
        /*
         Resolve by name, since the instance held by the authentication graph is serialized by value. An
         authenticator that cannot be resolved leaves the selection invalid, which is reported to the user as a
         client error, so a failure to resolve one is not raised as a server error either.
        */
        ApplicationAuthenticator applicationAuthenticator;
        try {
            applicationAuthenticator = ApplicationAuthenticatorManager.getInstance()
                    .getApplicationAuthenticatorByName(restoredAuthenticator.getName(), context.getTenantDomain());
        } catch (FrameworkException e) {
            LOG.error(String.format("Error while resolving the authenticator: %s configured for step: %d.",
                    requestedAuthenticator, stepConfig.getOrder()), e);
            return null;
        }
        if (applicationAuthenticator == null) {
            if (LOG.isDebugEnabled()) {
                LOG.debug(String.format("Could not resolve the authenticator: %s configured for step: %d.",
                        requestedAuthenticator, stepConfig.getOrder()));
            }
            return null;
        }
        restoredAuthenticator.setApplicationAuthenticator(applicationAuthenticator);
        try {
            if (!applicationAuthenticator.isSatisfyAuthenticatorPrerequisites(request, context)) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug(String.format("Authenticator: %s does not satisfy its prerequisites for step: %d.",
                            requestedAuthenticator, stepConfig.getOrder()));
                }
                return null;
            }
        } catch (AuthenticationFailedException e) {
            throw new FrameworkException(e.getErrorCode(), e.getMessage(), e);
        }
        /*
         The lookup this restores from accepts an entry only when its authenticator instance is loaded, so an entry
         the step already holds under this name but could not resolve is replaced rather than kept. Leaving it would
         let this request run on the restored copy while the next one fails to resolve the option again.
        */
        AuthenticatorConfig stepAuthenticator =
                findAuthenticator(stepConfig.getAuthenticatorList(), requestedAuthenticator);
        if (stepAuthenticator == null || stepAuthenticator.getApplicationAuthenticator() == null) {
            List<AuthenticatorConfig> authenticatorList = stepConfig.getAuthenticatorList() == null
                    ? new ArrayList<>() : new ArrayList<>(stepConfig.getAuthenticatorList());
            authenticatorList.remove(stepAuthenticator);
            authenticatorList.add(restoredAuthenticator);
            stepConfig.setAuthenticatorList(authenticatorList);
        }
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format("Restored the authenticator: %s configured for step: %d.",
                    requestedAuthenticator, stepConfig.getOrder()));
        }
        return restoredAuthenticator;
    }

    /**
     * Restore an identity provider the application configured for the given authenticator of this step, but an
     * authentication script removed from it.
     *
     * @param context                 Authentication context.
     * @param stepConfig              Configuration of the step being executed.
     * @param stepAuthenticatorConfig Authenticator configuration of the live step.
     * @param selectedIdp             Name of the identity provider the user selected.
     */
    protected void restoreConfiguredIdp(AuthenticationContext context, StepConfig stepConfig,
                                        AuthenticatorConfig stepAuthenticatorConfig, String selectedIdp) {

        if (!stepConfig.isAllAuthenticationOptionsSelectable() || stepAuthenticatorConfig.getIdps() == null) {
            return;
        }
        StepConfig configuredStep = getConfiguredStep(context, stepConfig);
        if (configuredStep == null) {
            return;
        }
        AuthenticatorConfig configuredAuthenticator =
                findAuthenticator(configuredStep.getAuthenticatorList(), stepAuthenticatorConfig.getName());
        if (configuredAuthenticator == null || configuredAuthenticator.getIdps() == null) {
            return;
        }
        IdentityProvider configuredIdp = configuredAuthenticator.getIdps().get(selectedIdp);
        if (configuredIdp == null) {
            return;
        }
        stepAuthenticatorConfig.getIdps().put(selectedIdp, configuredIdp);
        if (stepAuthenticatorConfig.getIdpNames() != null
                && !stepAuthenticatorConfig.getIdpNames().contains(selectedIdp)) {
            stepAuthenticatorConfig.getIdpNames().add(selectedIdp);
        }
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format("Restored the identity provider: %s configured for authenticator: %s of step: %d.",
                    selectedIdp, stepAuthenticatorConfig.getName(), stepConfig.getOrder()));
        }
    }
}

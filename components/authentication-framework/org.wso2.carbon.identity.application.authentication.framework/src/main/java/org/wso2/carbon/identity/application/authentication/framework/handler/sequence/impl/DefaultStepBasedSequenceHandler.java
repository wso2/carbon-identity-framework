/*
 * Copyright (c) 2013, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
 *
 * WSO2 Inc. licenses this file to you under the Apache License,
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

package org.wso2.carbon.identity.application.authentication.framework.handler.sequence.impl;

import org.apache.commons.collections.MapUtils;
import org.apache.commons.lang.ArrayUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.wso2.carbon.identity.application.authentication.framework.ApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.AuthenticationFlowHandler;
import org.wso2.carbon.identity.application.authentication.framework.FederatedApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.config.ConfigurationFacade;
import org.wso2.carbon.identity.application.authentication.framework.config.model.ApplicationConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.AuthenticatorConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.ExternalIdPConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.SequenceConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.StepConfig;
import org.wso2.carbon.identity.application.authentication.framework.context.AuthenticationContext;
import org.wso2.carbon.identity.application.authentication.framework.context.SessionContext;
import org.wso2.carbon.identity.application.authentication.framework.exception.FrameworkException;
import org.wso2.carbon.identity.application.authentication.framework.exception.MisconfigurationException;
import org.wso2.carbon.identity.application.authentication.framework.exception.UserIdNotFoundException;
import org.wso2.carbon.identity.application.authentication.framework.handler.sequence.StepBasedSequenceHandler;
import org.wso2.carbon.identity.application.authentication.framework.internal.FrameworkServiceDataHolder;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedIdPData;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedUser;
import org.wso2.carbon.identity.application.authentication.framework.model.ImpersonatedUser;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkUtils;
import org.wso2.carbon.identity.application.common.model.ClaimMapping;
import org.wso2.carbon.identity.application.common.model.ThreadLocalProvisioningServiceProvider;
import org.wso2.carbon.identity.application.common.util.IdentityApplicationManagementUtil;
import org.wso2.carbon.identity.application.mgt.ApplicationConstants;
import org.wso2.carbon.identity.central.log.mgt.utils.LogConstants;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.identity.core.util.IdentityUtil;
import org.wso2.carbon.idp.mgt.IdentityProviderManagementException;
import org.wso2.carbon.utils.DiagnosticLog;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.CONFIG_ALLOW_SP_REQUESTED_FED_CLAIMS_ONLY;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.CONFIG_ENABLE_LEGACY_FEDERATED_CLAIM_HANDLING;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.RequestParams.REQUESTED_SUBJECT;

/**
 * Default implementation of step based sequence handler.
 */
public class DefaultStepBasedSequenceHandler implements StepBasedSequenceHandler {

    private static final Log log = LogFactory.getLog(DefaultStepBasedSequenceHandler.class);
    private static volatile DefaultStepBasedSequenceHandler instance;
    private static boolean allowSPRequestedFedClaimsOnly = true;
    private static boolean enableLegacyFederatedClaimHandling = false;

    public static DefaultStepBasedSequenceHandler getInstance() {

        if (instance == null) {
            synchronized (DefaultStepBasedSequenceHandler.class) {
                if (instance == null) {
                    instance = new DefaultStepBasedSequenceHandler();
                }
            }
        }

        return instance;
    }

    static {
        if (StringUtils.isNotBlank(IdentityUtil.getProperty(CONFIG_ALLOW_SP_REQUESTED_FED_CLAIMS_ONLY))) {
            allowSPRequestedFedClaimsOnly =
                    Boolean.parseBoolean(IdentityUtil.getProperty(CONFIG_ALLOW_SP_REQUESTED_FED_CLAIMS_ONLY));
        }
        if (StringUtils.isNotBlank(IdentityUtil.getProperty(CONFIG_ENABLE_LEGACY_FEDERATED_CLAIM_HANDLING))) {
            enableLegacyFederatedClaimHandling = Boolean
                    .parseBoolean(IdentityUtil.getProperty(CONFIG_ENABLE_LEGACY_FEDERATED_CLAIM_HANDLING));
        }
    }

    /**
     * Executes the steps
     *
     * @param request
     * @param response
     * @throws FrameworkException
     * @throws FrameworkException
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AuthenticationContext context) throws FrameworkException {

        if (log.isDebugEnabled()) {
            log.debug("Executing the Step Based Authentication...");
        }

        while (!context.getSequenceConfig().isCompleted()) {

            int currentStep = context.getCurrentStep();

            // let's initialize the step count to 1 if this the beginning of the sequence
            if (currentStep == 0) {
                currentStep++;
                context.setCurrentStep(currentStep);

                if (LoggerUtils.isDiagnosticLogsEnabled()) {
                    Map<String, Object> stepMap = new HashMap<>();
                    context.getSequenceConfig().getStepMap().forEach((key, value) -> {
                        List<Map<String, Object>> stepConfigParams = new ArrayList<>();
                        value.getAuthenticatorList().forEach(authenticatorConfig -> {
                            Map<String, Object> authenticatorParams = new HashMap<>();
                            authenticatorParams.put(FrameworkConstants.LogConstants.AUTHENTICATOR_NAME,
                                    authenticatorConfig.getName());
                            authenticatorParams.put(FrameworkConstants.LogConstants.IDP_NAMES,
                                    authenticatorConfig.getIdpNames());
                            stepConfigParams.add(authenticatorParams);
                        });
                        stepMap.put(FrameworkConstants.LogConstants.STEP + " " + key.toString(), stepConfigParams);
                    });
                    LoggerUtils.triggerDiagnosticLogEvent(new DiagnosticLog.DiagnosticLogBuilder(
                            FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                            FrameworkConstants.LogConstants.ActionIDs.HANDLE_AUTH_REQUEST)
                            .inputParam(LogConstants.InputKeys.AUTHENTICATOR_NAME, context.getServiceProviderName())
                            .inputParam(LogConstants.InputKeys.TENANT_DOMAIN, context.getTenantDomain())
                            .inputParam(FrameworkConstants.LogConstants.STEPS, stepMap)
                            .resultMessage("Executing step-based authentication.")
                            .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION)
                            .resultStatus(DiagnosticLog.ResultStatus.SUCCESS));
                }
            }

            StepConfig stepConfig = context.getSequenceConfig().getStepMap().get(currentStep);

            // if the current step is completed
            if (stepConfig != null && stepConfig.isCompleted()) {
                stepConfig.setCompleted(false);
                stepConfig.setRetrying(false);

                // if the request didn't fail during the step execution
                if (context.isRequestAuthenticated()) {
                    if (log.isDebugEnabled()) {
                        log.debug("Step " + stepConfig.getOrder() + " is completed. Going to get the next one.");
                    }

                    currentStep = context.getCurrentStep() + 1;
                    context.setCurrentStep(currentStep);
                    stepConfig = context.getSequenceConfig().getStepMap().get(currentStep);

                } else {

                    if (log.isDebugEnabled()) {
                        log.debug("Authentication has failed in the Step " + (context.getCurrentStep()));
                    }

                    // A step aborted through the userAbort request parameter should not be retried, since the step
                    // handler would abort the step again for the same request.
                    boolean isUserAbort = Boolean.parseBoolean(
                            request.getParameter(FrameworkConstants.RequestParams.USER_ABORT));

                    // if the step contains multiple login options, we should give the user to retry
                    // authentication
                    if (stepConfig.isMultiOption() && !context.isPassiveAuthenticate() && !isUserAbort) {
                        stepConfig.setRetrying(true);
                        context.setRequestAuthenticated(true);
                    } else {
                        context.getSequenceConfig().setCompleted(true);
                        FrameworkUtils.resetAuthenticationContext(context);
                        continue;
                    }
                }

                FrameworkUtils.resetAuthenticationContext(context);
            }

            // if no further steps exists
            if (stepConfig == null) {

                if (log.isDebugEnabled()) {
                    log.debug("There are no more steps to execute.");
                }

                // if no step failed at authentication we should do post authentication work (e.g.
                // claim handling, provision etc)
                if (context.isRequestAuthenticated()) {

                    if (log.isDebugEnabled()) {
                        log.debug("Request is successfully authenticated.");
                    }

                    context.getSequenceConfig().setCompleted(true);
                    handlePostAuthentication(request, response, context);

                }

                // we should get out of steps now.
                if (log.isDebugEnabled()) {
                    log.debug("Step processing is completed.");
                }
                continue;
            }

            // if the sequence is not completed, we have work to do.
            if (log.isDebugEnabled()) {
                log.debug("Starting Step: " + stepConfig.getOrder());
            }

            FrameworkUtils.getStepHandler().handle(request, response, context);

            // if step is not completed, that means step wants to redirect to outside
            if (!stepConfig.isCompleted()) {
                if (log.isDebugEnabled()) {
                    log.debug("Step is not complete yet. Redirecting to outside.");
                }
                return;
            }

            context.setReturning(false);
        }

    }

    @SuppressWarnings("unchecked")
    protected void handlePostAuthentication(HttpServletRequest request,
                                            HttpServletResponse response,
                                            AuthenticationContext context) throws FrameworkException {

        if (log.isDebugEnabled()) {
            log.debug("Handling Post Authentication tasks");
        }

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        StringBuilder jsonBuilder = new StringBuilder();

        /* The shared user details resolved by the SharedUserIdentifierHandler are carried on the authenticated user
           of that step alone. Subsequent steps build their own authenticated user, so the details have to be copied
           over before claim handling runs, otherwise claims and app associated roles are resolved against the user's
           resident organization instead of the organization being accessed. */
        enrichSharedUserDetailsOfSteps(context);

        boolean subjectFoundInStep = false;
        boolean subjectAttributesFoundInStep = false;
        int stepCount = 1;
        Map<String, String> mappedAttrs = new HashMap<>();
        Map<ClaimMapping, String> authenticatedUserAttributes = new HashMap<>();

        boolean isAuthenticatorExecuted = false;
        boolean isFederatedAttributeStep = false;
        ImpersonatedUser impersonatedUser = null;
        for (Map.Entry<Integer, StepConfig> entry : sequenceConfig.getStepMap().entrySet()) {
            StepConfig stepConfig = entry.getValue();
            AuthenticatorConfig authenticatorConfig = stepConfig.getAuthenticatedAutenticator();
            if (authenticatorConfig == null) {
                //May have skipped from the script
                //ex: Different authentication sequences evaluated by the script
                continue;
            }
            ApplicationAuthenticator authenticator = authenticatorConfig.getApplicationAuthenticator();

            // If requested subject exist that means this is an impersonation requested.
            // Therefore, resolve the impersonated user for future references.
            String requestedSubject = resolveRequestedSubject(request, context);
            if (StringUtils.isNotBlank(requestedSubject)) {
                impersonatedUser = getImpersonatedUser(requestedSubject, context, stepConfig.getAuthenticatedUser());
            }

            if (!(authenticator instanceof AuthenticationFlowHandler)) {
                isAuthenticatorExecuted = true;
            }

            // build the authenticated idps JWT to send to the calling servlet.
            if (stepCount == 1) {
                jsonBuilder.append("\"idps\":");
                jsonBuilder.append("[");
            }

            // build the JSON object for this step
            jsonBuilder.append("{");
            jsonBuilder.append("\"idp\":\"").append(stepConfig.getAuthenticatedIdP()).append("\",");
            jsonBuilder.append("\"authenticator\":\"").append(authenticator.getName()).append("\"");

            if (stepCount != sequenceConfig.getStepMap().size()) {
                jsonBuilder.append("},");
            } else {
                // wrap up the JSON object
                jsonBuilder.append("}");
                jsonBuilder.append("]");

                sequenceConfig.setAuthenticatedIdPs(IdentityApplicationManagementUtil.getSignedJWT(
                        jsonBuilder.toString(), sequenceConfig.getApplicationConfig()
                                .getServiceProvider()));

                stepConfig.setSubjectIdentifierStep(!subjectFoundInStep);

                stepConfig.setSubjectAttributeStep(!subjectAttributesFoundInStep);
            }

            stepCount++;

            if (authenticator instanceof FederatedApplicationAuthenticator) {

                ExternalIdPConfig externalIdPConfig = null;
                try {
                    externalIdPConfig = ConfigurationFacade.getInstance()
                            .getIdPConfigByName(stepConfig.getAuthenticatedIdP(),
                                    context.getTenantDomain());
                } catch (IdentityProviderManagementException e) {
                    log.error("Exception while getting IdP by name", e);
                }

                context.setExternalIdP(externalIdPConfig);

                String originalExternalIdpSubjectValueForThisStep =
                        stepConfig.getAuthenticatedUser().getAuthenticatedSubjectIdentifier();

                if (externalIdPConfig == null) {
                    String errorMsg = "An External IdP cannot be null for a FederatedApplicationAuthenticator";
                    log.error(errorMsg);
                    throw new FrameworkException(errorMsg);
                }

                Map<ClaimMapping, String> extAttrs;
                Map<String, String> extAttibutesValueMap;
                Map<String, String> localClaimValues = null;
                Map<String, String> idpClaimValues = null;

                extAttrs = stepConfig.getAuthenticatedUser().getUserAttributes();
                extAttibutesValueMap = FrameworkUtils.getClaimMappings(extAttrs, false);

                if (stepConfig.isSubjectAttributeStep()) {

                    subjectAttributesFoundInStep = true;

                    if (mappedAttrs == null || mappedAttrs.isEmpty()) {
                        // do claim handling
                        mappedAttrs = handleClaimMappings(stepConfig, context,
                                extAttibutesValueMap, true);
                        // external claim values mapped to local claim uris.
                        localClaimValues = (Map<String, String>) context
                                .getProperty(FrameworkConstants.UNFILTERED_LOCAL_CLAIM_VALUES);

                        idpClaimValues = (Map<String, String>) context
                                .getProperty(FrameworkConstants.UNFILTERED_IDP_CLAIM_VALUES);
                    }
                }

                if (stepConfig.isSubjectIdentifierStep()) {
                    if (!stepConfig.isSubjectAttributeStep()) {
                        /*
                        Do claim mapping inorder to get subject claim uri requested. This is done only if the
                        step is not a subject attribute step. Because it is already done in the previous flow if
                        the step is a subject attribute step.
                        */
                        handleClaimMappings(stepConfig, context, extAttibutesValueMap, true);
                    }
                    subjectFoundInStep = true;
                    sequenceConfig.setAuthenticatedUser(new AuthenticatedUser(stepConfig.getAuthenticatedUser()));
                }
                if (stepConfig.isSubjectAttributeStep()) {

                    // Organization login has its own authenticator and is out of scope here.
                    isFederatedAttributeStep = !FrameworkConstants.ORGANIZATION_AUTHENTICATOR
                            .equals(authenticator.getName());

                    if (!sequenceConfig.getApplicationConfig().isMappedSubjectIDSelected()) {
                        // if we found the mapped subject - then we do not need to worry about
                        // finding attributes.

                        // if no requested claims are selected and sp claim dialect is not a standard dialect,
                        // send all local mapped claim values or idp claim values
                        ApplicationConfig appConfig = context.getSequenceConfig().getApplicationConfig();
                        // Either configuration turns this branch on; neither depends on the other.
                        if (MapUtils.isEmpty(appConfig.getRequestedClaimMappings()) &&
                                (!allowSPRequestedFedClaimsOnly
                                        || enableLegacyFederatedClaimHandling
                                        || !isSPStandardClaimDialect(context.getRequestType()))) {

                            // One or the other, not both, as this branch did before IS 6.0.0.
                            if (MapUtils.isNotEmpty(localClaimValues)) {
                                mappedAttrs = localClaimValues;
                            } else if (MapUtils.isNotEmpty(idpClaimValues)) {
                                mappedAttrs = idpClaimValues;
                            }
                        }
                        authenticatedUserAttributes = FrameworkUtils.buildClaimMappings(mappedAttrs);
                    }

                }

            } else {

                if (stepConfig.isSubjectIdentifierStep()) {
                    if (!stepConfig.isSubjectAttributeStep()) {
                        /*
                        Do claim mapping inorder to get subject claim uri requested. This is done only if the
                        step is not a subject attribute step. Because it is already done in the previous flow if
                        the step is a subject attribute step.
                        */
                        handleClaimMappings(stepConfig, context, null, false);
                    }
                    subjectFoundInStep = true;
                    sequenceConfig.setAuthenticatedUser(new AuthenticatedUser(stepConfig.getAuthenticatedUser()));

                    if (log.isDebugEnabled()) {
                        log.debug("Authenticated User: " + sequenceConfig.getAuthenticatedUser().getLoggableUserId());
                        log.debug("Authenticated User Tenant Domain: " + sequenceConfig.getAuthenticatedUser()
                                .getTenantDomain());
                    }
                }

                if (stepConfig.isSubjectAttributeStep()) {
                    subjectAttributesFoundInStep = true;
                    // local authentications
                    mappedAttrs = handleClaimMappings(stepConfig, context, null, false);
                    handleRoleMapping(context, sequenceConfig, mappedAttrs);
                    authenticatedUserAttributes = FrameworkUtils.buildClaimMappings(mappedAttrs);

                    if (StringUtils.isNotBlank(requestedSubject)) {
                        handleImpersonatedUserClaimMappings(impersonatedUser, sequenceConfig.getApplicationConfig(),
                                context.getRequestType(), context.getTenantDomain());
                    }
                }
            }
        }
        if (!isAuthenticatorExecuted) {
            String errorMsg = String.format("No authenticator have been executed in the authentication flow of " +
                    "application: %s in tenant-domain: %s", sequenceConfig.getApplicationConfig().getApplicationName
                    (), context.getTenantDomain());
            log.error(errorMsg);
            throw new MisconfigurationException(errorMsg);
        }

        if (sequenceConfig.getAuthenticatedUser() == null) {
            return;
        }

        // Set impersonated User in Authenticated User.
        sequenceConfig.getAuthenticatedUser().setImpersonatedUser(impersonatedUser);

        ApplicationConfig appConfig = context.getSequenceConfig().getApplicationConfig();
        List<ClaimMapping> selectedRequestedClaims = FrameworkServiceDataHolder.getInstance()
                .getHighestPriorityClaimFilter().getFilteredClaims(context, appConfig);

        // Decided by the configuration alone, not by what the claim mappings or the dialects resolve to.
        boolean retainFederatedAttributes = enableLegacyFederatedClaimHandling && isFederatedAttributeStep;

        // Pre IS 6.0.0 made one write here, the last one below. Skipping the other two leaves exactly that.
        if (retainFederatedAttributes) {
            // A requested claim can be left unresolved here, and pre IS 6.0.0 still asked for consent to it.
            context.setProperty(FrameworkConstants.LEGACY_FEDERATED_CLAIM_HANDLING, true);
            if (log.isDebugEnabled() && authenticatedUserAttributes.isEmpty()) {
                log.debug("Keeping the claims received from the federated identity provider since no claim "
                        + "the service provider requested resolved and "
                        + CONFIG_ENABLE_LEGACY_FEDERATED_CLAIM_HANDLING + " is set to true.");
            }
        } else {
            // Reset the user attributes returned from federate IdP if the requested claims are not empty.
            if (!selectedRequestedClaims.isEmpty()) {
                sequenceConfig.getAuthenticatedUser().setUserAttributes(Collections.unmodifiableMap(new HashMap<>()));
            }
            if (isSPStandardClaimDialect(context.getRequestType()) && authenticatedUserAttributes.isEmpty()) {
                sequenceConfig.getAuthenticatedUser().setUserAttributes(authenticatedUserAttributes);
            }
        }
        if (!authenticatedUserAttributes.isEmpty()) {
            sequenceConfig.getAuthenticatedUser().setUserAttributes(authenticatedUserAttributes);
        }

        /* If the authenticated user is identified as a shared user by the SharedUserIdentifierHandler,
         * need to enrich the final authenticated user object with the shared user details to be used in subsequent
         * steps.
         */
        enrichSharedUserDetails(context);
    }

    private void enrichSharedUserDetails(AuthenticationContext context) {

        enrichSequenceConfig(context);
        enrichAuthenticatedUserForLocalIdp(context);
    }

    /**
     * Copy the shared user details resolved by the SharedUserIdentifierHandler onto the authenticated user of every
     * other step of the sequence.
     *
     * @param context Authentication context.
     */
    private void enrichSharedUserDetailsOfSteps(AuthenticationContext context) {

        Optional<AuthenticatedUser> sharedUserIdentifiedInSequence =
                FrameworkUtils.getSharedUserIdentifiedInSequence(context);
        if (!sharedUserIdentifiedInSequence.isPresent()) {
            return;
        }
        AuthenticatedUser sharedUser = sharedUserIdentifiedInSequence.get();
        for (StepConfig stepConfig : context.getSequenceConfig().getStepMap().values()) {
            AuthenticatedUser stepUser = stepConfig.getAuthenticatedUser();
            if (stepUser == null || stepUser.isSharedUser()) {
                continue;
            }
            stepUser.setSharedUser(true);
            stepUser.setUserResidentOrganization(sharedUser.getUserResidentOrganization());
            stepUser.setAccessingOrganization(sharedUser.getAccessingOrganization());
            stepUser.setUserSharedOrganizationId(sharedUser.getAccessingOrganization());
            stepUser.setSharedUserId(sharedUser.getSharedUserId());
        }
    }

    private void enrichSequenceConfig(AuthenticationContext context) {

        if (context.getSequenceConfig().getAuthenticatedUser() == null ||
                context.getSequenceConfig().getAuthenticatedUser().isSharedUser()) {
            return;
        }

        Optional<AuthenticatedUser> sharedUserIdentifiedInSequence =
                FrameworkUtils.getSharedUserIdentifiedInSequence(context);
        if (sharedUserIdentifiedInSequence.isPresent()) {
            AuthenticatedUser authenticatedUser =
                    getEnrichedAuthenticatedUser(context, sharedUserIdentifiedInSequence.get());
            context.getSequenceConfig().setAuthenticatedUser(authenticatedUser);
        }
    }

    private AuthenticatedUser getEnrichedAuthenticatedUser(AuthenticationContext context,
                                                          AuthenticatedUser sharedUserIdentifiedInSequence) {

        AuthenticatedUser authenticatedUser = context.getSequenceConfig().getAuthenticatedUser();
        authenticatedUser.setSharedUser(true);
        authenticatedUser.setUserResidentOrganization(sharedUserIdentifiedInSequence
                .getUserResidentOrganization());
        authenticatedUser.setAccessingOrganization(sharedUserIdentifiedInSequence.getAccessingOrganization());
        authenticatedUser.setUserSharedOrganizationId(sharedUserIdentifiedInSequence.getAccessingOrganization());
        authenticatedUser.setSharedUserId(sharedUserIdentifiedInSequence.getSharedUserId());
        return authenticatedUser;
    }

    private void enrichAuthenticatedUserForLocalIdp(AuthenticationContext context) {

        AuthenticatedIdPData localIdPData = context.getCurrentAuthenticatedIdPs()
                .get(FrameworkConstants.LOCAL_IDP_NAME);
        if (localIdPData == null || localIdPData.getUser() == null || localIdPData.getUser().isSharedUser()) {
            return;
        }

        Optional<AuthenticatedUser> sharedUserIdentifiedInSequence =
                FrameworkUtils.getSharedUserIdentifiedInSequence(context);
        if (sharedUserIdentifiedInSequence.isPresent()) {
            AuthenticatedUser authenticatedIdpUser =
                    context.getCurrentAuthenticatedIdPs().get(FrameworkConstants.LOCAL_IDP_NAME).getUser();
            authenticatedIdpUser.setSharedUser(true);
            authenticatedIdpUser.setUserResidentOrganization(
                    sharedUserIdentifiedInSequence.get().getUserResidentOrganization());
            authenticatedIdpUser.setAccessingOrganization(
                    sharedUserIdentifiedInSequence.get().getAccessingOrganization());
            authenticatedIdpUser.setSharedUserId(sharedUserIdentifiedInSequence.get().getSharedUserId());
            context.getCurrentAuthenticatedIdPs().get(FrameworkConstants.LOCAL_IDP_NAME).setUser(authenticatedIdpUser);
        }
    }

    /**
     * This method handles the claim mappings for the impersonated user.
     * <p>
     * The stepConfig, sequenceConfig, and authentication context are mocked with the required details
     * and passed to the method to avoid any modification to the original variables.
     * The handleClaimMappings method should be improved so that the exact values set in the method can be
     * directly passed and get the claim mappings.
     *
     * @param impersonatedUser  the impersonated user object
     * @param applicationConfig the application configuration
     * @param requestType       the request type (e.g., OIDC, SAML, etc.)
     * @param tenantDomain      the tenant domain of the impersonated user
     * @throws FrameworkException if an error occurs while handling claim mappings
     */
    private void handleImpersonatedUserClaimMappings(ImpersonatedUser impersonatedUser,
                                                     ApplicationConfig applicationConfig, String requestType,
                                                     String tenantDomain) throws FrameworkException {

        // Prepare stepConfig.
        StepConfig stepConfig = new StepConfig();
        stepConfig.setAuthenticatedUser(impersonatedUser);
        stepConfig.setSubjectAttributeStep(true);
        // Prepare sequenceConfig.
        SequenceConfig sequenceConfig = new SequenceConfig();
        sequenceConfig.setApplicationConfig(applicationConfig);
        // Prepare authentication context.
        AuthenticationContext context = new AuthenticationContext();
        context.setSequenceConfig(sequenceConfig);
        context.setRequestType(requestType);
        context.setTenantDomain(tenantDomain);

        Map<String, String> mappedAttributes = handleClaimMappings(stepConfig, context,
                null, false);
        handleRoleMapping(context, sequenceConfig, mappedAttributes);
        impersonatedUser.setUserAttributes(FrameworkUtils.buildClaimMappings(mappedAttributes));
    }

    private String resolveRequestedSubject(HttpServletRequest request, AuthenticationContext context) {

        // Get the subject from request params.
        String requestedSubject = request.getParameter(REQUESTED_SUBJECT);

        // Get the subject from previously stored query string.
        if (requestedSubject == null) {
            requestedSubject = extractFromQueryParams(context);
        }

        // Get the subject from session context.
        if (requestedSubject == null) {
            SessionContext sessionContext = FrameworkUtils.getSessionContextFromCache(context.getSessionIdentifier(),
                    context.getLoginTenantDomain());
            if (sessionContext != null && sessionContext.getImpersonatedUser() != null) {
                requestedSubject = sessionContext.getImpersonatedUser();
            }
        }

        return requestedSubject;
    }

    private ImpersonatedUser getImpersonatedUser(String requestedSubject, AuthenticationContext context,
                                                 AuthenticatedUser impersonatingActor)
            throws FrameworkException {

        if (context.getSequenceConfig() != null && context.getSequenceConfig().getApplicationConfig() != null) {

            String tenantDomain = context.getTenantDomain();
            String accessingOrganization = impersonatingActor.getAccessingOrganization();
            String userResidentOrganization = impersonatingActor.getUserResidentOrganization();
            ApplicationConfig applicationConfig = context.getSequenceConfig().getApplicationConfig();

            // Impersonating actor is a shared user logging in through a shared app.
            if (StringUtils.isNotBlank(accessingOrganization) &&
                    StringUtils.isNotBlank(userResidentOrganization) &&
                    !accessingOrganization.equals(userResidentOrganization)) {
                userResidentOrganization = accessingOrganization;
            }

            try {
                // Create an impersonated user object using the requested subject.
                return new ImpersonatedUser(
                        FrameworkUtils.getImpersonatedUser(requestedSubject, tenantDomain,
                                accessingOrganization, userResidentOrganization, applicationConfig));
            } catch (UserIdNotFoundException e) {
                throw new FrameworkException("User ID not found for the impersonated user: " + requestedSubject, e);
            }
        }
        return null;
    }

    private String extractFromQueryParams(AuthenticationContext context) {

        String queryString = context.getQueryParams();
        if (StringUtils.isNotBlank(queryString)) {
            String[] pairs = queryString.split("&");
            for (String pair : pairs) {
                String[] keyValue = pair.split("=", 2);
                String key = URLDecoder.decode(keyValue[0], StandardCharsets.UTF_8);
                if (REQUESTED_SUBJECT.equals(key)) {
                    String requestedSubject = keyValue.length > 1 ?
                            URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8) : null;
                    return "null".equals(requestedSubject) ? null : requestedSubject;
                }
            }
        }
        return null;
    }

    /**
     * @param sequenceConfig
     * @param locallyMappedUserRoles String of user roles mapped according to Service Provider role mappings
     *                               seperated by the multi attribute separator
     * @return
     */
    protected String getServiceProviderMappedUserRoles(SequenceConfig sequenceConfig,
                                                       List<String> locallyMappedUserRoles) throws FrameworkException {
        return DefaultSequenceHandlerUtils.getServiceProviderMappedUserRoles(sequenceConfig, locallyMappedUserRoles);
    }

    private boolean isSPStandardClaimDialect(String clientType) {

        return (FrameworkConstants.RequestType.CLAIM_TYPE_OIDC.equals(clientType) ||
                FrameworkConstants.RequestType.CLAIM_TYPE_STS.equals(clientType) ||
                FrameworkConstants.RequestType.CLAIM_TYPE_OPENID.equals(clientType) ||
                FrameworkConstants.RequestType.CLAIM_TYPE_SCIM.equals(clientType));
    }

    private void handleRoleMapping(AuthenticationContext context, SequenceConfig sequenceConfig, Map<String, String>
            mappedAttrs) throws FrameworkException {

        String spRoleUri = getSpRoleClaimUri(sequenceConfig.getApplicationConfig());
        String[] roles = DefaultSequenceHandlerUtils.getRolesFromSPMappedClaims(context, sequenceConfig, mappedAttrs,
                spRoleUri);
        if (!ArrayUtils.isEmpty(roles)) {
            String standardRoleClaimUri = DefaultSequenceHandlerUtils.getStandardRoleClaimUri(context,
                    spRoleUri, sequenceConfig);
            String spMappedAttributes = getServiceProviderMappedUserRoles(sequenceConfig, Arrays.asList(roles));
            mappedAttrs.put(spRoleUri, spMappedAttributes);
            mappedAttrs.put(standardRoleClaimUri, spMappedAttributes);
        }
    }

    /**
     * @param appConfig
     * @return
     */
    protected String getSpRoleClaimUri(ApplicationConfig appConfig) throws FrameworkException {

        return DefaultSequenceHandlerUtils.getSpRoleClaimUri(appConfig);
    }

    /**
     * @param stepConfig
     * @param context
     * @param extAttrs
     * @param isFederatedClaims
     * @return
     */
    protected Map<String, String> handleClaimMappings(StepConfig stepConfig,
                                                      AuthenticationContext context,
                                                      Map<String, String> extAttrs,
                                                      boolean isFederatedClaims) throws FrameworkException {
        Map<String, String> mappedAttrs;
        try {
            mappedAttrs = FrameworkUtils.getClaimHandler().handleClaimMappings(stepConfig, context,
                    extAttrs, isFederatedClaims);
            return mappedAttrs;
        } catch (FrameworkException e) {
            log.error("Claim handling failed!", e);
        }
        // Claim handling failed. So we are returning an empty map.
        return Collections.emptyMap();
    }

    @Deprecated
    @Override
    public void callJitProvisioning(String subjectIdentifier, AuthenticationContext context,
                                    List<String> mappedRoles, Map<String, String> extAttributesValueMap)
            throws FrameworkException {

        handleJitProvisioning(subjectIdentifier, context, mappedRoles, extAttributesValueMap);
    }

    @Override
    public void callJitProvisioningWithV2Roles(String subjectIdentifier, AuthenticationContext context,
                                               List<String> assignedRoleIdList,
                                               Map<String, String> extAttributesValueMap) throws FrameworkException {

        handleJitProvisioningWithV2Roles(subjectIdentifier, context, assignedRoleIdList, extAttributesValueMap);
    }

    /**
     * Handle JIT provisioning with v1 roles.
     *
     * @param context               Authentication context.
     * @param mappedRoles           Mapped roles.
     * @param extAttributesValueMap Attribute value map.
     * @throws FrameworkException If an error occurred while handling JIT provisioning.
     */
    protected void handleJitProvisioning(String subjectIdentifier, AuthenticationContext context,
                                         List<String> mappedRoles, Map<String, String> extAttributesValueMap)
            throws FrameworkException {

        try {
            String userStoreDomain = getProvisioningUserstoreDomain(context.getExternalIdP(), extAttributesValueMap);

            // Setup thread local variable to be consumed by the provisioning framework.
            setThreadLocalProvisioningServiceProvider(context);
            setLocalUnfilteredClaimsForNullValues(context, extAttributesValueMap);
            setIdPRoleToLocalRoleMappingToThreadLocal(context);
            setAttributeSyncMethodToThreadLocal(context);

            FrameworkUtils.getProvisioningHandler()
                    .handle(mappedRoles, subjectIdentifier, extAttributesValueMap, userStoreDomain,
                            context.getTenantDomain());
        } catch (FrameworkException e) {
            log.error("User provisioning failed!", e);
        } finally {
            IdentityUtil.threadLocalProperties.get().remove(FrameworkConstants.IDP_TO_LOCAL_ROLE_MAPPING);
            IdentityApplicationManagementUtil.resetThreadLocalProvisioningServiceProvider();
        }
    }

    /**
     * Handle JIT provisioning with v2 roles.
     *
     * @param context               Authentication context.
     * @param assignedRoleIdList    Assigned Role ID list.
     * @param extAttributesValueMap Attribute value map.
     * @throws FrameworkException If an error occurred while handling JIT provisioning.
     */
    protected void handleJitProvisioningWithV2Roles(String subjectIdentifier, AuthenticationContext context,
                                                    List<String> assignedRoleIdList,
                                                    Map<String, String> extAttributesValueMap)
            throws FrameworkException {

        try {
            String userStoreDomain = getProvisioningUserstoreDomain(context.getExternalIdP(), extAttributesValueMap);

            // Setup thread local variable to be consumed by the provisioning framework.
            setThreadLocalProvisioningServiceProvider(context);
            setLocalUnfilteredClaimsForNullValues(context, extAttributesValueMap);
            setAttributeSyncMethodToThreadLocal(context);
            setIdpGroupSyncMethodToThreadLocal(context);
            setJitProvisioningFlowThreadLocal();

            FrameworkUtils.getProvisioningHandler()
                    .handleWithV2Roles(assignedRoleIdList, subjectIdentifier, extAttributesValueMap, userStoreDomain,
                            context.getTenantDomain(), context);
        } catch (FrameworkException e) {
            if (FrameworkUtils.isAuthenticationFailOnJitFail()) {
                throw e;
            }
            log.error("User provisioning failed!", e);
        } finally {
            IdentityUtil.threadLocalProperties.get().remove(FrameworkConstants.IDP_GROUP_SYNC_METHOD);
            IdentityUtil.threadLocalProperties.get().remove(FrameworkConstants.IS_JIT_PROVISIONING_FLOW);
            IdentityApplicationManagementUtil.resetThreadLocalProvisioningServiceProvider();
        }
    }

    /**
     * Returns the local claim uri that is mapped for the IdP role claim uri configured.
     * If no role claim uri is configured for the IdP returns the local role claim 'http://wso2.org/claims/role'.
     *
     * @param externalIdPConfig IdP configurations
     * @return local claim uri mapped for the IdP role claim uri.
     * @throws FrameworkException
     */
    protected String getLocalClaimUriMappedForIdPRoleClaim(ExternalIdPConfig externalIdPConfig) throws
            FrameworkException {
        return FrameworkUtils.getLocalClaimUriMappedForIdPRoleClaim(externalIdPConfig);
    }

    /**
     * Returns the provisioning userstore domain.
     *
     * @param externalIdPConfig External IdP config.
     * @param extAttributesValueMap Attributes value map.
     * @return Provisioning userstore domain.
     */
    private String getProvisioningUserstoreDomain(ExternalIdPConfig externalIdPConfig,
                                                  Map<String, String> extAttributesValueMap) {

        String provisioningUserStoreId = externalIdPConfig.getProvisioningUserStoreId();
        String provisioningClaimUri = externalIdPConfig.getProvisioningUserStoreClaimURI();
        String userStoreDomain = null;
        if (provisioningUserStoreId != null) {
            userStoreDomain = provisioningUserStoreId;
        } else if (provisioningClaimUri != null) {
            userStoreDomain = extAttributesValueMap.get(provisioningClaimUri);
        }
        return userStoreDomain;
    }

    /**
     * Set the provisioning service provider to the thread local.
     *
     * @param context Authentication context.
     */
    private void setThreadLocalProvisioningServiceProvider(AuthenticationContext context) {

        String serviceProviderName = context.getSequenceConfig().getApplicationConfig().getApplicationName();
        ThreadLocalProvisioningServiceProvider serviceProvider = new ThreadLocalProvisioningServiceProvider();
        serviceProvider.setServiceProviderName(serviceProviderName);
        serviceProvider.setJustInTimeProvisioning(true);
        serviceProvider.setClaimDialect(ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT);
        serviceProvider.setTenantDomain(context.getTenantDomain());
        IdentityApplicationManagementUtil.setThreadLocalProvisioningServiceProvider(serviceProvider);
    }

    /**
     * Set the local unfiltered claims for null values.
     *
     * @param context Authentication context.
     * @param extAttributesValueMap Attribute value map.
     */
    private void setLocalUnfilteredClaimsForNullValues(AuthenticationContext context,
                                                       Map<String, String> extAttributesValueMap) {

        Map<String, String> localUnfilteredClaimsForNullValues =
                (Map<String, String>) context
                        .getProperty(FrameworkConstants.UNFILTERED_LOCAL_CLAIMS_FOR_NULL_VALUES);
        if (MapUtils.isNotEmpty(localUnfilteredClaimsForNullValues)) {
            extAttributesValueMap.putAll(localUnfilteredClaimsForNullValues);
        }
    }

    /**
     * Set the IdP to local role mapping to the thread local.
     *
     * @param context Authentication context.
     */
    private void setIdPRoleToLocalRoleMappingToThreadLocal(AuthenticationContext context) {

        List<String> idpToLocalRoleMapping = new ArrayList<String>(
                context.getExternalIdP().getRoleMappings().values());
        IdentityUtil.threadLocalProperties.get().put(FrameworkConstants.IDP_TO_LOCAL_ROLE_MAPPING,
                idpToLocalRoleMapping);
    }

    /**
     * Set attribute sync method to thread local.
     *
     * @param context Authentication context.
     */
    private void setAttributeSyncMethodToThreadLocal(AuthenticationContext context) {

        IdentityUtil.threadLocalProperties.get().put(FrameworkConstants.ATTRIBUTE_SYNC_METHOD,
                context.getExternalIdP().getAttributeSyncMethod());
    }

    /**
     * Set IDP group sync method to thread local.
     *
     * @param context Authentication context.
     */
    private void setIdpGroupSyncMethodToThreadLocal(AuthenticationContext context) {
        IdentityUtil.threadLocalProperties.get().put(FrameworkConstants.IDP_GROUP_SYNC_METHOD,
                context.getExternalIdP().getIdpGroupSyncMethod());
    }

    /**
     * Set JIT provisioning flow to thread local.
     *
     * @param isJitProvisioningFlow Whether the current flow is a JIT provisioning flow.
     */
    private void setJitProvisioningFlowThreadLocal() {
        IdentityUtil.threadLocalProperties.get().put(FrameworkConstants.IS_JIT_PROVISIONING_FLOW, true);
    }
}

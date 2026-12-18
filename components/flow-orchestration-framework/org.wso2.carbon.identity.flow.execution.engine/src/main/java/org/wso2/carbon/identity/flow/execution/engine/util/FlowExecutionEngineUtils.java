/*
 * Copyright (c) 2025-2026, WSO2 LLC. (https://www.wso2.com) All Rights Reserved.
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.flow.execution.engine.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang.ArrayUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.wso2.carbon.context.PrivilegedCarbonContext;
import org.wso2.carbon.identity.application.authentication.framework.cache.AuthenticationRequestCacheEntry;
import org.wso2.carbon.identity.application.authentication.framework.exception.FrameworkException;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticationRequest;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkUtils;
import org.wso2.carbon.identity.application.common.IdentityApplicationManagementException;
import org.wso2.carbon.identity.application.common.model.ApplicationBasicInfo;
import org.wso2.carbon.identity.application.common.model.InboundAuthenticationRequestConfig;
import org.wso2.carbon.identity.application.common.model.Property;
import org.wso2.carbon.identity.application.common.model.ServiceProvider;
import org.wso2.carbon.identity.application.common.util.IdentityApplicationConstants;
import org.wso2.carbon.identity.application.mgt.ApplicationManagementService;
import org.wso2.carbon.identity.application.mgt.ApplicationMgtUtil;
import org.wso2.carbon.identity.base.IdentityRuntimeException;
import org.wso2.carbon.identity.core.ServiceURLBuilder;
import org.wso2.carbon.identity.core.URLBuilderException;
import org.wso2.carbon.identity.core.util.IdentityCoreConstants;
import org.wso2.carbon.identity.core.util.IdentityTenantUtil;
import org.wso2.carbon.identity.core.util.IdentityUtil;
import org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages;
import org.wso2.carbon.identity.flow.execution.engine.Constants.FlowExecutionConfigs;
import org.wso2.carbon.identity.flow.execution.engine.cache.FlowExecCtxCache;
import org.wso2.carbon.identity.flow.execution.engine.cache.FlowExecCtxCacheEntry;
import org.wso2.carbon.identity.flow.execution.engine.cache.FlowExecCtxCacheKey;
import org.wso2.carbon.identity.event.IdentityEventException;
import org.wso2.carbon.identity.event.event.Event;
import org.wso2.carbon.identity.flow.execution.engine.exception.FlowEngineClientException;
import org.wso2.carbon.identity.flow.execution.engine.exception.FlowEngineException;
import org.wso2.carbon.identity.flow.execution.engine.exception.FlowEngineServerException;
import org.wso2.carbon.identity.flow.execution.engine.graph.TaskExecutionNode;
import org.wso2.carbon.identity.flow.execution.engine.internal.FlowExecutionEngineDataHolder;
import org.wso2.carbon.identity.flow.execution.engine.model.ExecutorResponse;
import org.wso2.carbon.identity.flow.execution.engine.model.FlowExecutionContext;
import org.wso2.carbon.identity.flow.execution.engine.model.FlowExecutionStep;
import org.wso2.carbon.identity.flow.execution.engine.model.FlowOrganization;
import org.wso2.carbon.identity.flow.execution.engine.model.FlowUser;
import org.wso2.carbon.identity.flow.execution.engine.model.NodeResponse;
import org.wso2.carbon.identity.flow.mgt.Constants;
import org.wso2.carbon.identity.flow.mgt.Constants.SystemRuntimeValues;
import org.wso2.carbon.identity.flow.mgt.exception.FlowMgtFrameworkException;
import org.wso2.carbon.identity.flow.mgt.model.ExecutorDTO;
import org.wso2.carbon.identity.flow.mgt.model.FlowConfigDTO;
import org.wso2.carbon.identity.flow.mgt.model.FlowRuntimeValueDTO;
import org.wso2.carbon.identity.flow.mgt.model.GraphConfig;
import org.wso2.carbon.identity.flow.mgt.model.NodeConfig;
import org.wso2.carbon.identity.flow.mgt.utils.FlowMgtUtils;
import org.wso2.carbon.identity.flow.mgt.utils.FlowVariableUtils;
import org.wso2.carbon.identity.input.validation.mgt.exceptions.InputValidationMgtException;
import org.wso2.carbon.identity.input.validation.mgt.model.ValidationConfiguration;
import org.wso2.carbon.identity.sts.passive.ui.cache.SessionDataCache;
import org.wso2.carbon.identity.sts.passive.ui.cache.SessionDataCacheEntry;
import org.wso2.carbon.identity.sts.passive.ui.cache.SessionDataCacheKey;
import org.wso2.carbon.identity.sts.passive.ui.dto.SessionDTO;
import org.wso2.carbon.user.core.UserCoreConstants;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.wso2.carbon.identity.application.mgt.ApplicationConstants.MY_ACCOUNT_APPLICATION_NAME;
import static org.wso2.carbon.identity.event.IdentityEventConstants.Event.POST_FLOW_EXECUTION_STEP_EVENT;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.APPLICATION_ID;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.CONTEXT_ID;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.CURRENT_NODE_ID;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.CURRENT_NODE_RESPONSE_STATUS;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.CURRENT_NODE_RESPONSE_TYPE;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.CURRENT_NODE_TYPE;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.ERROR_CODE;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.EXECUTOR_NAME;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.FLOW_TYPE;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.RUNTIME_VALUES;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.STEP_TYPE;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.TENANT_DOMAIN;
import static org.wso2.carbon.identity.event.IdentityEventConstants.EventProperty.USER_ID;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ORGANIZATION_AUTO_LOGIN_URL;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.PROVISIONED_TENANT_DOMAIN;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.USERNAME_CLAIM_URI;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_FLOW_NOT_FOUND;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_FLOW_TYPE_NOT_PROVIDED;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_GET_APP_CONFIG_FAILURE;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_GET_DEFAULT_FLOW_FAILURE;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_GET_INPUT_VALIDATION_CONFIG_FAILURE;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_INVALID_FLOW_ID;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_TENANT_RESOLVE_FAILURE;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_TENANT_RESOLVE_FROM_ORGANIZATION_FAILURE;
import static org.wso2.carbon.identity.flow.execution.engine.Constants.ErrorMessages.ERROR_CODE_UNDEFINED_FLOW_ID;
import static org.wso2.carbon.identity.input.validation.mgt.utils.Constants.Configs.EMAIL_FORMAT_VALIDATOR;
import static org.wso2.carbon.user.core.UserCoreConstants.APPLICATION_DOMAIN;
import static org.wso2.carbon.user.core.UserCoreConstants.INTERNAL_DOMAIN;
import static org.wso2.carbon.user.core.UserCoreConstants.WORKFLOW_DOMAIN;

/**
 * Utility class for flow engine.
 */
public class FlowExecutionEngineUtils {

    private static final Log LOG = LogFactory.getLog(FlowExecutionEngineUtils.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final String USERNAME = "username";
    private static final String PASSIVE_STS_SIGNIN_ACTION = "wsignin1.0";
    private static final String PASSIVE_STS_CALLER_PATH = "/passivests";


    /**
     * Add flow context to cache.
     *
     * @param context Flow context.
     */
    public static void addFlowContextToCache(FlowExecutionContext context) throws FlowEngineException {

        addFlowContextToCache(context.getContextIdentifier(), context);
    }

    /**
     * Add flow context to cache with provided key.
     *
     * @param cacheKeyIdentifier Cache key identifier.
     * @param context            Flow context.
     * @throws FlowEngineException Flow engine exception.
     */
    public static void addFlowContextToCache(String cacheKeyIdentifier, FlowExecutionContext context)
            throws FlowEngineException {

        if (StringUtils.isBlank(cacheKeyIdentifier)) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Cache key identifier is blank. Skipping adding flow context to cache.");
            }
            return;
        }
        // Persist an optimized version of the context in the cache and flow context store.
        optimizeContext(context);
        FlowExecCtxCacheEntry cacheEntry = new FlowExecCtxCacheEntry(context);
        FlowExecCtxCacheKey cacheKey = new FlowExecCtxCacheKey(cacheKeyIdentifier);
        FlowExecCtxCache.getInstance().clearCacheEntry(cacheKey);
        FlowExecCtxCache.getInstance().addToCache(cacheKey, cacheEntry);
        if (LOG.isDebugEnabled()) {
            LOG.debug("Flow context added to cache for context id: " + cacheKeyIdentifier);
        }
    }

    /**
     * Retrieve flow context from cache.
     *
     * @param contextId Context identifier.
     * @return Flow context.
     * @throws FlowEngineException Flow engined exception.
     */
    public static FlowExecutionContext retrieveFlowContextFromCache(String contextId)
            throws FlowEngineException {

        if (contextId == null) {
            throw handleClientException(ERROR_CODE_UNDEFINED_FLOW_ID);
        }
        FlowExecCtxCacheEntry entry =
                FlowExecCtxCache.getInstance().getValueFromCache(new FlowExecCtxCacheKey(contextId));
        if (entry == null) {
            throw handleClientException(ERROR_CODE_INVALID_FLOW_ID, contextId);
        }
        return populateOptimizedContext(entry);
    }

    /**
     * Remove flow context from cache.
     *
     * @param contextId Context identifier.
     */
    public static void removeFlowContextFromCache(String contextId) throws FlowEngineException {

        if (contextId == null) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Context id is null. Hence skipping removing the flow context from cache.");
            }
            return;
        }
        FlowExecCtxCache.getInstance().clearCacheEntry(new FlowExecCtxCacheKey(contextId));
        if (LOG.isDebugEnabled()) {
            LOG.debug("Flow context removed from cache for context id: " + contextId + ".");
        }
    }

    private static void optimizeContext(FlowExecutionContext context) {

        context.setGraphConfig(null);
    }

    private static FlowExecutionContext populateOptimizedContext(FlowExecCtxCacheEntry entry)
            throws FlowEngineServerException {

        FlowExecutionContext context = entry.getContext();
        if (context != null) {
            String flowType = context.getFlowType();
            try {
                context.setGraphConfig(
                        FlowExecutionEngineDataHolder.getInstance().getFlowMgtService()
                                .getGraphConfig(flowType, IdentityTenantUtil.getTenantId(context.getTenantDomain())));
            } catch (FlowMgtFrameworkException e) {
                throw handleServerException(flowType, ERROR_CODE_GET_DEFAULT_FLOW_FAILURE, flowType,
                        context.getTenantDomain(), e);
            }
        }
        return context;
    }

    /**
     * Initiate the flow context.
     *
     * @param tenantDomain  Tenant domain.
     * @param applicationId Application ID.
     * @return Flow context.
     * @throws FlowEngineException Flow engine exception.
     */
    public static FlowExecutionContext initiateContext(String tenantDomain, String applicationId, String flowType)
            throws FlowEngineException {

        try {
            if (StringUtils.isBlank(flowType)) {
                throw handleClientException(flowType, ERROR_CODE_FLOW_TYPE_NOT_PROVIDED);
            }
            FlowExecutionContext context = new FlowExecutionContext();
            int tenantId = IdentityTenantUtil.getTenantId(tenantDomain);
            GraphConfig graphConfig =
                    FlowExecutionEngineDataHolder.getInstance().getFlowMgtService()
                            .getGraphConfig(flowType, tenantId);

            if (graphConfig == null) {
                throw handleServerException(flowType, ERROR_CODE_FLOW_NOT_FOUND, flowType, tenantDomain);
            }
            context.setTenantDomain(tenantDomain);
            context.setGraphConfig(graphConfig);
            context.setContextIdentifier(UUID.randomUUID().toString());
            context.setApplicationId(applicationId);
            context.setFlowType(flowType);
            initializeRuntimeValues(context);

            FlowConfigDTO flowConfigDTO = FlowExecutionEngineDataHolder.getInstance().getFlowMgtService()
                    .getFlowConfig(flowType, IdentityTenantUtil.getTenantId(tenantDomain));
            if (flowConfigDTO != null) {
                context.setGenerateAuthenticationAssertion(Boolean.parseBoolean(
                        flowConfigDTO.getFlowCompletionConfig(Constants.FlowCompletionConfig.IS_AUTO_LOGIN_ENABLED))
                );
            }

            return context;
        } catch (IdentityRuntimeException e) {
            throw handleServerException(flowType, ERROR_CODE_TENANT_RESOLVE_FAILURE, tenantDomain);
        } catch (FlowMgtFrameworkException e) {
            throw handleServerException(flowType, ERROR_CODE_GET_DEFAULT_FLOW_FAILURE, flowType, tenantDomain);
        }
    }

    /**
     * Rollback the flow context.
     *
     * @param contextId Context identifier.
     */
    public static void rollbackContext(String flowType, String contextId) {

        if (StringUtils.isBlank(contextId)) {
            LOG.debug("Context id is null or empty. Hence skipping rollback of the flow context.");
            return;
        }
        try {
            FlowExecutionContext context = retrieveFlowContextFromCache(contextId);
            if (context != null) {
                context.getCompletedNodes().forEach((config) -> {
                    if (Constants.NodeTypes.TASK_EXECUTION.equals(config.getType())) {
                        try {
                            new TaskExecutionNode().rollback(context, config);
                        } catch (FlowEngineException ex) {
                            LOG.error("Error occurred while executing rollback for node: " + config.getId(), ex);
                        }
                    }
                });
            }
        } catch (FlowEngineException e) {
            if (e instanceof FlowEngineClientException) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Client error occurred while retrieving the flow context with flow id: " + contextId, e);
                }
            } else {
                LOG.error("Server error occurred while retrieving the flow context with flow id: " + contextId, e);
            }
        }
    }

    /**
     * Handle the flow engine server exceptions.
     *
     * @param error Error message.
     * @param e     Throwable.
     * @param data  The error message data.
     * @return FlowEngineServerException.
     */
    public static FlowEngineServerException handleServerException(ErrorMessages error, Throwable e, Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineServerException(error.getCode(), error.getMessage(), description, e);
    }

    /**
     * Handle the flow engine server exceptions.
     *
     * @param error Error message.
     * @param data  The error message data.
     * @return FlowEngineServerException.
     */
    public static FlowEngineServerException handleServerException(ErrorMessages error, Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineServerException(error.getCode(), error.getMessage(), description);
    }

    /**
     * Handle the flow engine server exceptions.
     *
     * @param flowType Flow type.
     * @param error Error message.
     * @param e     Throwable.
     * @param data  The error message data.
     * @return FlowEngineServerException.
     */
    public static FlowEngineServerException handleServerException(String flowType, ErrorMessages error, Throwable e,
                                                                  Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineServerException(flowType, error.getCode(), error.getMessage(), description, e);
    }

    /**
     * Handle the flow engine server exceptions.
     *
     * @param flowType Flow type.
     * @param error Error message.
     * @param data  The error message data.
     * @return FlowEngineServerException.
     */
    public static FlowEngineServerException handleServerException(String flowType, ErrorMessages error,
                                                                  Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineServerException(flowType, error.getCode(), error.getMessage(), description);
    }


    /**
     * Handle the flow engine server exceptions.
     *
     * @param flowType Flow type.
     * @param response Executor response.
     * @return FlowEngineServerException.
     */
    public static FlowEngineServerException handleServerException(String flowType, ExecutorResponse response) {

        String errorMsg = response.getErrorMessage();
        String errorCode = response.getErrorCode();
        String errorDescription = response.getErrorDescription();
        Throwable throwable = response.getThrowable();
        return new FlowEngineServerException(flowType, errorCode, errorMsg, errorDescription, throwable);
    }
    /**
     * Handle the flow engine client exceptions.
     *
     * @param error Error message.
     * @param e     Throwable.
     * @param data  The error message data.
     * @return FlowEngineClientException.
     */
    public static FlowEngineClientException handleClientException(ErrorMessages error, Throwable e, Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineClientException(error.getCode(), error.getMessage(), description, e);
    }

    /**
     * Handle the flow engine client exceptions.
     *
     * @param error Error message.
     * @param data  The error message data.
     * @return FlowEngineClientException.
     */
    public static FlowEngineClientException handleClientException(ErrorMessages error, Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineClientException(error.getCode(), error.getMessage(), description);
    }

    /**
     * Handle the flow engine client exceptions.
     *
     * @param flowType Flow type.
     * @param error Error message.
     * @param e     Throwable.
     * @param data  The error message data.
     * @return FlowEngineClientException.
     */
    public static FlowEngineClientException handleClientException(String flowType, ErrorMessages error, Throwable e,
                                                                  Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineClientException(flowType, error.getCode(), error.getMessage(), description, e);
    }

    /**
     * Handle the flow engine client exceptions.
     *
     * @param flowType Flow type.
     * @param error Error message.
     * @param data  The error message data.
     * @return FlowEngineClientException.
     */
    public static FlowEngineClientException handleClientException(String flowType, ErrorMessages error,
                                                                  Object... data) {

        String description = error.getDescription();
        if (ArrayUtils.isNotEmpty(data)) {
            description = String.format(description, data);
        }
        return new FlowEngineClientException(flowType, error.getCode(), error.getMessage(), description);
    }

    /**
     * Handle the flow engine client exceptions.
     *
     * @param flowType Flow type.
     * @param response Executor response.
     * @return FlowEngineClientException.
     */
    public static FlowEngineClientException handleClientException(String flowType, ExecutorResponse response) {

        String errorMsg = response.getErrorMessage();
        String errorCode = response.getErrorCode();
        String errorDescription = response.getErrorDescription();
        Throwable throwable = response.getThrowable();
        return new FlowEngineClientException(flowType, errorCode, errorMsg, errorDescription, throwable);
    }

    /**
     * Build the MyAccount access URL.
     *
     * @param tenantDomain Tenant domain.
     * @return MyAccount Access URL.
     */
    public static String buildMyAccountAccessURL(String tenantDomain) throws FlowEngineServerException {

        String myAccountAccessUrl = getApplicationAccessUrlByAppName(tenantDomain, MY_ACCOUNT_APPLICATION_NAME);
        if (StringUtils.isBlank(myAccountAccessUrl)) {
            myAccountAccessUrl = ApplicationMgtUtil.getMyAccountAccessUrlFromServerConfig(tenantDomain);
        }
        return myAccountAccessUrl;
    }

    /**
     * Resolve the flow completion redirection URL.
     *
     * @param context Flow context.
     * @return Redirection URL.
     * @throws FlowEngineServerException Flow engine exception.
     */
    public static String resolveCompletionRedirectionUrl(FlowExecutionContext context)
            throws FlowEngineServerException {

        String completedTenantDomain = resolveCompletedTenantDomain(context);
        if (!completedTenantDomain.equals(context.getTenantDomain())) {
            return resolveOrganizationCompletionRedirectionUrl(context);
        }

        String redirectionUrl = getApplicationAccessUrlByAppId(context.getTenantDomain(), context.getApplicationId());

        // If the application access URL is not available, we will use the MyAccount access URL.
        if (StringUtils.isBlank(redirectionUrl)) {
            redirectionUrl = buildMyAccountAccessURL(context.getTenantDomain());
        }
        return redirectionUrl;
    }

    /**
     * Resolve the tenant where the flow provisioned the user. This is the flow tenant unless the flow created an
     * organization and provisioned the user inside it.
     *
     * @param context Flow context.
     * @return Tenant domain of the provisioned user.
     */
    public static String resolveCompletedTenantDomain(FlowExecutionContext context) {

        String provisionedTenantDomain = (String) context.getProperty(PROVISIONED_TENANT_DOMAIN);
        if (StringUtils.isNotBlank(provisionedTenantDomain)) {
            return provisionedTenantDomain;
        }
        return context.getTenantDomain();
    }

    private static String resolveOrganizationCompletionRedirectionUrl(FlowExecutionContext context)
            throws FlowEngineServerException {

        FlowOrganization organization = context.getFlowOrganization();
        String organizationId = organization != null ? organization.getOrganizationId() : null;
        if (StringUtils.isBlank(organizationId)) {
            return null;
        }
        return buildOrganizationApplicationAccessUrl(context.getTenantDomain(), organizationId,
                resolveOrganizationApplication(context),
                getApplicationAccessUrlByAppId(context.getTenantDomain(), context.getApplicationId()));
    }

    /**
     * Create the authentication request that establishes a session for a user whose flow completed, so the browser
     * can submit the generated user assertion. The request is created for the tenant where the user was provisioned
     * and is flagged as an assertion based login, so the assertion is accepted by the authentication framework.
     *
     * @param context Flow context.
     * @return Session data key, request type and Commonauth URL, or an empty map when the request cannot be created.
     * @throws FlowEngineServerException Flow engine exception.
     */
    public static Map<String, String> createCompletionAuthenticationRequest(FlowExecutionContext context)
            throws FlowEngineServerException {

        if (StringUtils.isBlank(context.getApplicationId())) {
            LOG.warn("Skipping the post-completion auto login because the application that started the flow is "
                    + "unknown. Flow: " + context.getContextIdentifier());
            return Collections.emptyMap();
        }
        ServiceProvider application = resolveCompletionApplication(context);
        if (isPassiveSTSApplication(application) && StringUtils.isBlank(getOAuthClientId(application))) {
            try {
                return createPassiveSTSCompletionAuthenticationRequest(context, application);
            } catch (NoClassDefFoundError e) {
                LOG.warn("Skipping the passive STS auto login because the passive STS component is not available. "
                        + "Flow: " + context.getContextIdentifier(), e);
                return Collections.emptyMap();
            }
        }
        if (resolveCompletedTenantDomain(context).equals(context.getTenantDomain())) {
            return createFlowTenantAuthenticationRequest(context, application);
        }
        return createOrganizationAuthenticationRequest(context, application);
    }

    /**
     * Create the authentication request that establishes a session in the organization where the flow provisioned
     * the user, so the browser can submit the generated user assertion there.
     *
     * @param context Flow context.
     * @return Session data key, request type and Commonauth URL of the organization, or an empty map when the user
     * was provisioned in the flow tenant.
     * @throws FlowEngineServerException Flow engine exception.
     */
    public static Map<String, String> createOrganizationAuthenticationRequest(FlowExecutionContext context)
            throws FlowEngineServerException {

        if (resolveCompletedTenantDomain(context).equals(context.getTenantDomain())) {
            return Collections.emptyMap();
        }
        return createOrganizationAuthenticationRequest(context, resolveOrganizationApplication(context));
    }

    private static Map<String, String> createOrganizationAuthenticationRequest(FlowExecutionContext context,
            ServiceProvider application) throws FlowEngineServerException {

        if (resolveCompletedTenantDomain(context).equals(context.getTenantDomain())) {
            return Collections.emptyMap();
        }
        FlowOrganization organization = context.getFlowOrganization();
        if (organization == null || StringUtils.isBlank(organization.getOrganizationId())) {
            LOG.warn("Skipping the organization auto login because the provisioned organization is unknown. Flow: "
                    + context.getContextIdentifier());
            return Collections.emptyMap();
        }
        String clientId = getOAuthClientId(application);
        // The fallback is only used for non-portal applications. Resolve it only when the application is
        // available and is not a portal, so a failure to read it does not skip an otherwise valid auto login.
        String fallbackAccessUrl = null;
        if (application != null && StringUtils.isBlank(getPortalApplicationPath(application))) {
            fallbackAccessUrl = getApplicationAccessUrlByAppId(context.getTenantDomain(),
                    context.getApplicationId());
        }
        String callerPath = buildOrganizationApplicationAccessUrl(context.getTenantDomain(),
                organization.getOrganizationId(), application, fallbackAccessUrl);
        if (StringUtils.isBlank(clientId) || StringUtils.isBlank(callerPath)) {
            LOG.warn("Skipping the organization auto login because the application is not shared with the "
                    + "organization: " + resolveCompletedTenantDomain(context) + ". Share the application with the "
                    + "organization to enable auto login. Flow: " + context.getContextIdentifier());
            return Collections.emptyMap();
        }
        String commonAuthUrl;
        try {
            commonAuthUrl = ServiceURLBuilder.create()
                    .addPath("o/" + organization.getOrganizationId(), FrameworkConstants.COMMONAUTH)
                    .build(IdentityUtil.getHostName()).getAbsolutePublicURL();
        } catch (URLBuilderException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, context.getApplicationId(),
                    context.getTenantDomain());
        }
        return cacheAuthenticationRequest(context, resolveCompletedTenantDomain(context), clientId, callerPath,
                commonAuthUrl, organization.getOrganizationId());
    }

    /**
     * Create the post-completion authentication request for a user provisioned in the flow tenant. The request is
     * flagged for assertion based login so the assertion is accepted when it is submitted to the tenant commonauth.
     *
     * @param context Flow context.
     * @return Session data key, request type and Commonauth URL of the flow tenant, or an empty map when the
     * application cannot be resolved.
     * @throws FlowEngineServerException Flow engine exception.
     */
    private static Map<String, String> createFlowTenantAuthenticationRequest(FlowExecutionContext context,
            ServiceProvider application) throws FlowEngineServerException {

        String clientId = getOAuthClientId(application);
        String callerPath = resolveCompletionRedirectionUrl(context);
        if (StringUtils.isBlank(clientId)) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Skipping the post-completion auto login because the application has no OAuth/OIDC "
                        + "inbound configuration. Flow: " + context.getContextIdentifier());
            }
            return Collections.emptyMap();
        }
        if (StringUtils.isBlank(callerPath)) {
            LOG.warn("Skipping the post-completion auto login because the access URL of the flow tenant could not "
                    + "be resolved. Flow: " + context.getContextIdentifier());
            return Collections.emptyMap();
        }
        String commonAuthUrl;
        try {
            commonAuthUrl = ServiceURLBuilder.create().addPath(FrameworkConstants.COMMONAUTH)
                    .build(IdentityUtil.getHostName()).getAbsolutePublicURL();
        } catch (URLBuilderException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, context.getApplicationId(),
                    context.getTenantDomain());
        }
        return cacheAuthenticationRequest(context, context.getTenantDomain(), clientId, callerPath, commonAuthUrl,
                context.getTenantDomain());
    }

    private static Map<String, String> cacheAuthenticationRequest(FlowExecutionContext context, String tenantDomain,
            String clientId, String callerPath, String commonAuthUrl, String target) {

        AuthenticationRequest authenticationRequest = new AuthenticationRequest();
        authenticationRequest.setTenantDomain(tenantDomain);
        authenticationRequest.setRelyingParty(clientId);
        authenticationRequest.setType(FrameworkConstants.RequestType.CLAIM_TYPE_OIDC);
        authenticationRequest.setUserAssertionFlow(true);
        authenticationRequest.setCommonAuthCallerPath(URLEncoder.encode(callerPath, StandardCharsets.UTF_8));

        AuthenticationRequestCacheEntry cacheEntry = new AuthenticationRequestCacheEntry(authenticationRequest);
        String sessionDataKey = UUID.randomUUID().toString();
        cacheEntry.setValidityPeriod(TimeUnit.MINUTES.toNanos(IdentityUtil.getOperationCleanUpTimeout()));
        Object previousCacheTenant = setCacheTenant(tenantDomain);
        try {
            FrameworkUtils.addAuthenticationRequestToCache(sessionDataKey, cacheEntry);
        } finally {
            restoreCacheTenant(previousCacheTenant);
        }
        if (LOG.isDebugEnabled()) {
            LOG.debug("Created completion authentication request for application: " + clientId + " in: " + target
                    + ". Flow: " + context.getContextIdentifier());
        }

        Map<String, String> autoLoginData = new HashMap<>();
        autoLoginData.put(FrameworkConstants.SESSION_DATA_KEY, sessionDataKey);
        autoLoginData.put(FrameworkConstants.RequestParams.TYPE, FrameworkConstants.RequestType.CLAIM_TYPE_OIDC);
        autoLoginData.put(ORGANIZATION_AUTO_LOGIN_URL, commonAuthUrl);
        return autoLoginData;
    }

    private static ServiceProvider resolveOrganizationApplication(FlowExecutionContext context)
            throws FlowEngineServerException {

        ApplicationManagementService applicationManagementService =
                FlowExecutionEngineDataHolder.getInstance().getApplicationManagementService();
        try {
            String provisionedTenantDomain = resolveCompletedTenantDomain(context);
            if (provisionedTenantDomain.equals(context.getTenantDomain())) {
                return applicationManagementService.getApplicationByResourceId(context.getApplicationId(),
                        context.getTenantDomain());
            }
            if (StringUtils.isBlank(context.getApplicationId())) {
                return null;
            }
            ServiceProvider application = applicationManagementService.getApplicationByResourceId(
                    context.getApplicationId(), context.getTenantDomain());
            if (application == null) {
                return null;
            }
            // The user was provisioned in a different organization. A shared application is a separate application
            // in the organization with its own resource ID and OAuth client, so resolve the organization copy by
            // name. SaaS applications are not copied into the organization, so use the application in the flow
            // tenant when the organization copy is not available.
            ServiceProvider organizationApplication = null;
            try {
                organizationApplication = applicationManagementService.getServiceProvider(
                        application.getApplicationName(), provisionedTenantDomain);
            } catch (IdentityApplicationManagementException e) {
                LOG.warn("The application that started the flow is not available in the provisioned organization: "
                        + provisionedTenantDomain + ". Flow: " + context.getContextIdentifier(), e);
            }
            if (organizationApplication != null) {
                return organizationApplication;
            }
            return application.isSaasApp() ? application : null;
        } catch (IdentityApplicationManagementException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, context.getApplicationId(),
                    context.getTenantDomain());
        }
    }

    /**
     * Create the post-completion authentication request for an application that uses the passive STS (WS-Federation)
     * inbound protocol. The passive STS servlet looks up its own session data by the session data key when the
     * authentication framework returns to it, so the session data and the authentication request are created here
     * under the same key.
     *
     * @param context     Flow context.
     * @param application Application that started the flow, resolved in the tenant where the user was provisioned.
     * @return Session data key, request type and Commonauth URL, or an empty map when the request cannot be created.
     * @throws FlowEngineServerException Flow engine exception.
     */
    private static Map<String, String> createPassiveSTSCompletionAuthenticationRequest(
            FlowExecutionContext context, ServiceProvider application) throws FlowEngineServerException {

        InboundAuthenticationRequestConfig passiveStsConfig = getInboundAuthenticationConfig(application,
                IdentityApplicationConstants.PassiveSTS.NAME);
        if (passiveStsConfig == null) {
            return Collections.emptyMap();
        }
        String realm = passiveStsConfig.getInboundAuthKey();
        String replyUrl = getInboundAuthProperty(passiveStsConfig,
                IdentityApplicationConstants.PassiveSTS.PASSIVE_STS_REPLY_URL);
        if (StringUtils.isBlank(realm) || StringUtils.isBlank(replyUrl)) {
            LOG.warn("Skipping the passive STS auto login because the realm or the reply URL is not configured for "
                    + "the application: " + context.getApplicationId() + ". Flow: " + context.getContextIdentifier());
            return Collections.emptyMap();
        }
        String tenantDomain = resolveCompletedTenantDomain(context);
        if (isOrganizationProvisioned(context)) {
            FlowOrganization organization = context.getFlowOrganization();
            if (organization == null || StringUtils.isBlank(organization.getOrganizationId())) {
                LOG.warn("Skipping the passive STS auto login because the provisioned organization is unknown. Flow: "
                        + context.getContextIdentifier());
                return Collections.emptyMap();
            }
        }
        String sessionDataKey = UUID.randomUUID().toString();

        SessionDTO sessionDTO = new SessionDTO();
        sessionDTO.setAction(PASSIVE_STS_SIGNIN_ACTION);
        sessionDTO.setRealm(realm);
        sessionDTO.setReplyTo(replyUrl);
        sessionDTO.setTenantDomain(tenantDomain);
        SessionDataCacheEntry sessionDataCacheEntry = new SessionDataCacheEntry();
        sessionDataCacheEntry.setSessionDTO(sessionDTO);

        AuthenticationRequest authenticationRequest = new AuthenticationRequest();
        authenticationRequest.setTenantDomain(tenantDomain);
        authenticationRequest.setRelyingParty(realm);
        authenticationRequest.setType(IdentityApplicationConstants.PassiveSTS.NAME);
        authenticationRequest.setUserAssertionFlow(true);
        authenticationRequest.setCommonAuthCallerPath(URLEncoder.encode(buildPassiveSTSCallerPath(context),
                StandardCharsets.UTF_8));
        Map<String, String[]> requestQueryParams = new HashMap<>();
        requestQueryParams.put("wa", new String[]{PASSIVE_STS_SIGNIN_ACTION});
        requestQueryParams.put("wtrealm", new String[]{realm});
        requestQueryParams.put("wreply", new String[]{replyUrl});
        authenticationRequest.setRequestQueryParams(requestQueryParams);
        AuthenticationRequestCacheEntry cacheEntry = new AuthenticationRequestCacheEntry(authenticationRequest);
        cacheEntry.setValidityPeriod(TimeUnit.MINUTES.toNanos(IdentityUtil.getOperationCleanUpTimeout()));

        Object previousCacheTenant = setCacheTenant(tenantDomain);
        try {
            SessionDataCache.getInstance().addToCache(new SessionDataCacheKey(sessionDataKey),
                    sessionDataCacheEntry);
            FrameworkUtils.addAuthenticationRequestToCache(sessionDataKey, cacheEntry);
        } finally {
            restoreCacheTenant(previousCacheTenant);
        }

        Map<String, String> autoLoginData = new HashMap<>();
        autoLoginData.put(FrameworkConstants.SESSION_DATA_KEY, sessionDataKey);
        autoLoginData.put(FrameworkConstants.RequestParams.TYPE, IdentityApplicationConstants.PassiveSTS.NAME);
        autoLoginData.put(ORGANIZATION_AUTO_LOGIN_URL, buildCommonAuthUrl(context));
        return autoLoginData;
    }

    /**
     * Authentication related caches select the tenant space through
     * {@link FrameworkUtils#getLoginTenantDomainFromContext()}, which reads the tenant from the thread local
     * {@code TenantNameFromContext} when tenanted sessions are enabled. Point the cache write at the tenant where
     * the user was provisioned, so the endpoint that reads it resolves the same cache.
     *
     * @param tenantDomain Tenant where the user was provisioned.
     * @return The previous tenant value that must be restored by the caller.
     */
    private static Object setCacheTenant(String tenantDomain) {

        if (!IdentityTenantUtil.isTenantedSessionsEnabled()) {
            return null;
        }
        Map<String, Object> threadLocalProperties = IdentityUtil.threadLocalProperties.get();
        Object previousTenant = threadLocalProperties.get(IdentityCoreConstants.TENANT_NAME_FROM_CONTEXT);
        threadLocalProperties.put(IdentityCoreConstants.TENANT_NAME_FROM_CONTEXT, tenantDomain);
        return previousTenant;
    }

    private static void restoreCacheTenant(Object previousTenant) {

        if (!IdentityTenantUtil.isTenantedSessionsEnabled()) {
            return;
        }
        Map<String, Object> threadLocalProperties = IdentityUtil.threadLocalProperties.get();
        if (previousTenant == null) {
            threadLocalProperties.remove(IdentityCoreConstants.TENANT_NAME_FROM_CONTEXT);
        } else {
            threadLocalProperties.put(IdentityCoreConstants.TENANT_NAME_FROM_CONTEXT, previousTenant);
        }
    }

    private static ServiceProvider resolveCompletionApplication(FlowExecutionContext context)
            throws FlowEngineServerException {

        if (resolveCompletedTenantDomain(context).equals(context.getTenantDomain())) {
            try {
                return FlowExecutionEngineDataHolder.getInstance().getApplicationManagementService()
                        .getApplicationByResourceId(context.getApplicationId(), context.getTenantDomain());
            } catch (IdentityApplicationManagementException e) {
                throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, context.getApplicationId(),
                        context.getTenantDomain());
            }
        }
        return resolveOrganizationApplication(context);
    }

    private static boolean isPassiveSTSApplication(ServiceProvider application) {

        return getInboundAuthenticationConfig(application, IdentityApplicationConstants.PassiveSTS.NAME) != null;
    }

    private static InboundAuthenticationRequestConfig getInboundAuthenticationConfig(
            ServiceProvider application, String inboundType) {

        if (application == null || application.getInboundAuthenticationConfig() == null
                || application.getInboundAuthenticationConfig().getInboundAuthenticationRequestConfigs() == null) {
            return null;
        }
        for (InboundAuthenticationRequestConfig inboundConfig : application.getInboundAuthenticationConfig()
                .getInboundAuthenticationRequestConfigs()) {
            if (inboundType.equalsIgnoreCase(inboundConfig.getInboundAuthType())) {
                return inboundConfig;
            }
        }
        return null;
    }

    private static String getInboundAuthProperty(InboundAuthenticationRequestConfig inboundConfig,
                                                 String propertyName) {

        if (inboundConfig.getProperties() == null) {
            return null;
        }
        for (Property property : inboundConfig.getProperties()) {
            if (propertyName.equalsIgnoreCase(property.getName())) {
                return property.getValue();
            }
        }
        return null;
    }

    private static String buildPassiveSTSCallerPath(FlowExecutionContext context) throws FlowEngineServerException {

        try {
            FlowOrganization organization = context.getFlowOrganization();
            if (isOrganizationProvisioned(context) && organization != null
                    && StringUtils.isNotBlank(organization.getOrganizationId())) {
                return ServiceURLBuilder.create()
                        .addPath("o/" + organization.getOrganizationId(), PASSIVE_STS_CALLER_PATH)
                        .build().getRelativeInternalURL();
            }
            return ServiceURLBuilder.create().addPath(PASSIVE_STS_CALLER_PATH)
                    .build().getRelativeInternalURL();
        } catch (URLBuilderException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, context.getApplicationId(),
                    context.getTenantDomain());
        }
    }

    private static String buildCommonAuthUrl(FlowExecutionContext context) throws FlowEngineServerException {

        try {
            FlowOrganization organization = context.getFlowOrganization();
            if (isOrganizationProvisioned(context) && organization != null
                    && StringUtils.isNotBlank(organization.getOrganizationId())) {
                return ServiceURLBuilder.create()
                        .addPath("o/" + organization.getOrganizationId(), FrameworkConstants.COMMONAUTH)
                        .build(IdentityUtil.getHostName()).getAbsolutePublicURL();
            }
            return ServiceURLBuilder.create().addPath(FrameworkConstants.COMMONAUTH)
                    .build(IdentityUtil.getHostName()).getAbsolutePublicURL();
        } catch (URLBuilderException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, context.getApplicationId(),
                    context.getTenantDomain());
        }
    }

    private static boolean isOrganizationProvisioned(FlowExecutionContext context) {

        return !resolveCompletedTenantDomain(context).equals(context.getTenantDomain());
    }

    private static String getOAuthClientId(ServiceProvider application) {

        if (application == null || application.getInboundAuthenticationConfig() == null
                || application.getInboundAuthenticationConfig().getInboundAuthenticationRequestConfigs() == null) {
            return null;
        }
        for (InboundAuthenticationRequestConfig inboundConfig : application.getInboundAuthenticationConfig()
                .getInboundAuthenticationRequestConfigs()) {
            String authType = inboundConfig.getInboundAuthType();
            if (FrameworkConstants.StandardInboundProtocols.OAUTH2.equals(authType)
                    || FrameworkConstants.OIDC.equals(authType)) {
                return inboundConfig.getInboundAuthKey();
            }
        }
        return null;
    }

    /**
     * Build the access URL of an application inside an organization. The application is shared with the
     * organization from the tenant that owns it, so it is resolved from there.
     *
     * @param applicationOwnerTenantDomain Tenant domain of the application owner.
     * @param organizationId               Organization ID.
     * @param application                  Application that started the flow.
     * @param fallbackAccessUrl            Access URL of the main application.
     * @return Organization qualified access URL, or null when the application has no access URL.
     * @throws FlowEngineServerException Flow engine exception.
     */
    private static String buildOrganizationApplicationAccessUrl(String applicationOwnerTenantDomain,
            String organizationId, ServiceProvider application, String fallbackAccessUrl)
            throws FlowEngineServerException {

        if (StringUtils.isBlank(organizationId) || application == null) {
            return null;
        }
        String appPath = getPortalApplicationPath(application);
        if (StringUtils.isBlank(appPath)) {
            // The application is not a portal, so use its shared access URL, falling back to the main application.
            String accessUrl = application.getAccessUrl();
            return StringUtils.isNotBlank(accessUrl) ? accessUrl : fallbackAccessUrl;
        }
        try {
            String serverUrl = IdentityUtil.getServerURL(appPath, true, true);
            return serverUrl.replace(appPath, FrameworkConstants.TENANT_CONTEXT_PREFIX + applicationOwnerTenantDomain
                    + FrameworkConstants.ORGANIZATION_CONTEXT_PREFIX + organizationId + appPath);
        } catch (IdentityRuntimeException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, applicationOwnerTenantDomain,
                    organizationId);
        }
    }

    private static String getPortalApplicationPath(ServiceProvider application) {

        if (application == null) {
            return null;
        }
        if (ApplicationMgtUtil.isConsole(application.getApplicationName())) {
            return FrameworkConstants.Application.CONSOLE_APP_PATH;
        }
        if (ApplicationMgtUtil.isMyAccount(application.getApplicationName())) {
            return FrameworkConstants.Application.MY_ACCOUNT_APP_PATH;
        }
        return null;
    }

    /**
     * Get the application access URL.
     *
     * @param tenantDomain  Tenant domain.
     * @param applicationId Application ID.
     * @return Application access URL.
     * @throws FlowEngineServerException Flow engine exception.
     */
    private static String getApplicationAccessUrlByAppId(String tenantDomain, String applicationId)
            throws FlowEngineServerException {

        ApplicationBasicInfo application;
        ApplicationManagementService applicationManagementService =
                FlowExecutionEngineDataHolder.getInstance().getApplicationManagementService();
        try {
            application = applicationManagementService.getApplicationBasicInfoByResourceId(applicationId, tenantDomain);
            if (application != null) {
                return application.getAccessUrl();
            }
        } catch (IdentityApplicationManagementException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, applicationId, tenantDomain);
        }
        return null;
    }

    /**
     * Get the application access URL by application name.
     *
     * @param tenantDomain Tenant domain.
     * @param appName      Application name.
     * @return Application access URL.
     * @throws FlowEngineServerException Flow engine framework exception.
     */
    private static String getApplicationAccessUrlByAppName(String tenantDomain, String appName)
            throws FlowEngineServerException {

        ApplicationBasicInfo application;
        ApplicationManagementService applicationManagementService =
                FlowExecutionEngineDataHolder.getInstance().getApplicationManagementService();
        try {
            application = applicationManagementService.getApplicationBasicInfoByName(appName, tenantDomain);
            if (application != null) {
                return application.getAccessUrl();
            }
        } catch (IdentityApplicationManagementException e) {
            throw handleServerException(ERROR_CODE_GET_APP_CONFIG_FAILURE, e, appName, tenantDomain);
        }
        return null;
    }

    public static Map<String, Object> getMapFromJSONString(String json) throws FlowEngineServerException {

        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            throw handleServerException(
                    ErrorMessages.ERROR_CODE_NODE_RESPONSE_PROCESSING_FAILURE, e,
                    "JSON String to Map conversion failed.");
        }
    }

    public static boolean isEmailUsernameValidator(String tenantDomain) throws FlowEngineServerException {

        List<String> usernameValidators = getUsernameValidators(tenantDomain);
        return usernameValidators.contains(EMAIL_FORMAT_VALIDATOR);
    }

    private static List<String> getUsernameValidators(String tenantDomain) throws FlowEngineServerException {

        List<String> usernameValidators = new ArrayList<>();
        try {
            List<ValidationConfiguration> validationConfigurations = FlowExecutionEngineDataHolder.getInstance()
                    .getInputValidationManagementService().getInputValidationConfiguration(tenantDomain);
            for (ValidationConfiguration config : validationConfigurations) {
                if (!USERNAME.equals(config.getField())) {
                    continue;
                }

                if (config.getRules() != null && !config.getRules().isEmpty()) {
                    config.getRules().forEach(rule -> {
                        usernameValidators.add(rule.getValidatorName());
                    });
                }
            }
        } catch (InputValidationMgtException e) {
            LOG.error("Error while retrieving input validation configurations for tenant: " + tenantDomain, e);
            throw handleServerException(ERROR_CODE_GET_INPUT_VALIDATION_CONFIG_FAILURE, e, tenantDomain);
        }
        return usernameValidators;
    }

    /**
     * Resolve tenant domain from the current carbon context.
     *
     * @return Tenant domain.
     * @throws FlowEngineServerException Flow engine server exception.
     */
    public static String resolveTenantDomain() throws FlowEngineServerException {

        String tenantName = PrivilegedCarbonContext.getThreadLocalCarbonContext().getTenantDomain();
        String appResidentOrgId = PrivilegedCarbonContext.getThreadLocalCarbonContext()
                .getApplicationResidentOrganizationId();
        if (StringUtils.isNotBlank(appResidentOrgId)) {
            try {
                tenantName = FrameworkUtils.resolveTenantDomainFromOrganizationId(appResidentOrgId);
            } catch (FrameworkException e) {
                throw handleServerException(ERROR_CODE_TENANT_RESOLVE_FROM_ORGANIZATION_FAILURE, e, appResidentOrgId);
            }
        }
        return tenantName;
    }

    private static void publishFlowExecutionEvent(FlowExecutionContext context, FlowExecutionStep step, String errorCode) {

        if (context == null) {
            return;
        }

        if (context.getCurrentNode() == null) {
            return;
        }

        Map<String, Object> properties = getEventProperties(context, step, errorCode);

        Event event = new Event(POST_FLOW_EXECUTION_STEP_EVENT, properties);
        try {
            FlowExecutionEngineDataHolder.getInstance().getIdentityEventService().handleEvent(event);
        } catch (IdentityEventException e) {
            LOG.error("Error while publishing flow execution event for flow id: " +
                    context.getContextIdentifier(), e);
        }
    }

    /**
     * Publish a flow execution step event with the current step result, context data, and tenant domain.
     *
     * @param context Flow execution context.
     * @param step    Current flow execution step.
     */
    public static void publishFlowExecutionSuccessEvent(FlowExecutionContext context, FlowExecutionStep step) {

        publishFlowExecutionEvent(context, step, null);
    }

    /**
     * Publish a flow execution step event with the current step result, context data, and tenant domain.
     *
     * @param context   Flow execution context.
     * @param errorCode Error code representing the failure reason.
     */
    public static void publishFlowExecutionFailureEvent(FlowExecutionContext context, String errorCode) {

        publishFlowExecutionEvent(context, null, errorCode);
    }

    private static Map<String, Object> getEventProperties(FlowExecutionContext context, FlowExecutionStep step,
                                                          String errorCode) {

        Map<String, Object> properties = new HashMap<>();

        NodeResponse currentNodeResponse = context.getCurrentNodeResponse();
        NodeConfig currentNode = context.getCurrentNode();
        ExecutorDTO executorConfig = currentNode.getExecutorConfig();
        if (currentNodeResponse != null && currentNodeResponse.getError() != null) {
            errorCode = currentNodeResponse.getError();
        }

        properties.put(FLOW_TYPE, context.getFlowType());
        properties.put(STEP_TYPE, step != null ? step.getStepType() : null);
        properties.put(CURRENT_NODE_ID, currentNode.getId());
        properties.put(CURRENT_NODE_TYPE, currentNode.getType());
        properties.put(CONTEXT_ID, context.getContextIdentifier());
        properties.put(TENANT_DOMAIN, context.getTenantDomain());
        properties.put(APPLICATION_ID, context.getApplicationId());
        properties.put(EXECUTOR_NAME, executorConfig != null ? executorConfig.getName() : null);
        properties.put(ERROR_CODE, errorCode);
        if (currentNodeResponse != null) {
            properties.put(CURRENT_NODE_RESPONSE_STATUS, currentNodeResponse.getStatus());
            properties.put(CURRENT_NODE_RESPONSE_TYPE, currentNodeResponse.getType());
        }
        if (context.getFlowUser() != null && StringUtils.isNotBlank(context.getFlowUser().getUserId())) {
            properties.put(USER_ID, context.getFlowUser().getUserId());
        }
        properties.put(RUNTIME_VALUES, getEventRuntimeValues(context));
        return properties;
    }

    private static Map<String, Object> getEventRuntimeValues(FlowExecutionContext context) {

        Map<String, Object> eventRuntimeValues = new HashMap<>();
        Map<String, Object> contextRuntimeValues = context.getRuntimeValues();
        Object abTestingKey = contextRuntimeValues != null ?
                contextRuntimeValues.get(SystemRuntimeValues.AB_TESTING_KEY) : null;
        if (abTestingKey != null) {
            eventRuntimeValues.put(SystemRuntimeValues.AB_TESTING_KEY, abTestingKey);
        }
        return eventRuntimeValues;
    }

    /**
     * Resolve the user store domain of a user who is not identified yet, from the username they gave.
     * A registering user is created in the user store the username names, or else in the default user
     * store for registration, falling back to the primary user store -- the same store the provisioning
     * executor creates them in.
     *
     * @param context Flow execution context.
     */
    public static void resolveUserStoreDomain(FlowExecutionContext context) {

        FlowUser user = context.getFlowUser();
        if (user == null || StringUtils.isNotBlank(user.getUserId()) || user.getClaims() == null) {
            return;
        }
        String username = user.getClaims().get(USERNAME_CLAIM_URI);
        if (StringUtils.isBlank(username)) {
            return;
        }
        if (Constants.FlowTypes.REGISTRATION.getType().equals(context.getFlowType())) {
            user.setUserStoreDomain(userStoreDomainOf(username));
            return;
        }
        // Outside registration, only a username that names its domain says anything about the user's store.
        if (StringUtils.isBlank(user.getUserStoreDomain())
                && username.indexOf(UserCoreConstants.DOMAIN_SEPARATOR) > 0) {
            user.setUserStoreDomain(userStoreDomainOf(username));
        }
    }

    /**
     * Resolve the user store domain a registering user is created in, from the given username.
     */
    public static String userStoreDomainOf(String username) {

        int separatorIndex = username.indexOf(UserCoreConstants.DOMAIN_SEPARATOR);
        if (separatorIndex > 0) {
            String domain = username.substring(0, separatorIndex);
            if (INTERNAL_DOMAIN.equalsIgnoreCase(domain) || WORKFLOW_DOMAIN.equalsIgnoreCase(domain) ||
                    APPLICATION_DOMAIN.equalsIgnoreCase(domain)) {
                return domain.substring(0, 1).toUpperCase(Locale.ENGLISH)
                        + domain.substring(1).toLowerCase(Locale.ENGLISH);
            }
            return domain.toUpperCase(Locale.ENGLISH);
        }
        String defaultDomain = IdentityUtil.getProperty(FlowExecutionConfigs.REGISTRATION_DEFAULT_USER_STORE_PROPERTY);
        return StringUtils.isNotBlank(defaultDomain) ? defaultDomain.trim().toUpperCase(Locale.ENGLISH)
                : IdentityUtil.getPrimaryDomainName().toUpperCase(Locale.ENGLISH);
    }

    private static void initializeRuntimeValues(FlowExecutionContext context) {

        if (!FlowMgtUtils.isFlowVariablesEnabled() || context.getGraphConfig() == null ||
                context.getGraphConfig().getFlowVariables() == null) {
            return;
        }

        List<FlowRuntimeValueDTO> runtimeValues = context.getGraphConfig().getFlowVariables().getRuntimeValues();
        for (FlowRuntimeValueDTO runtimeValue : runtimeValues) {
            Object value = FlowVariableUtils.toValue(runtimeValue.getDataType(), runtimeValue.getValue());
            context.getRuntimeValues().put(runtimeValue.getName(), value);
        }
    }
}

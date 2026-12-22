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

package org.wso2.carbon.identity.application.authentication.framework.handler.claims.impl;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.collections.MapUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.wso2.carbon.CarbonConstants;
import org.wso2.carbon.base.MultitenantConstants;
import org.wso2.carbon.identity.application.authentication.framework.ApplicationAuthenticator;
import org.wso2.carbon.identity.application.authentication.framework.config.builder.FileBasedConfigurationBuilder;
import org.wso2.carbon.identity.application.authentication.framework.config.model.ApplicationConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.ExternalIdPConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.SequenceConfig;
import org.wso2.carbon.identity.application.authentication.framework.config.model.StepConfig;
import org.wso2.carbon.identity.application.authentication.framework.context.AuthenticationContext;
import org.wso2.carbon.identity.application.authentication.framework.exception.FrameworkException;
import org.wso2.carbon.identity.application.authentication.framework.exception.UserIdNotFoundException;
import org.wso2.carbon.identity.application.authentication.framework.handler.approles.ApplicationRolesResolver;
import org.wso2.carbon.identity.application.authentication.framework.handler.claims.ClaimHandler;
import org.wso2.carbon.identity.application.authentication.framework.handler.sequence.impl.DefaultSequenceHandlerUtils;
import org.wso2.carbon.identity.application.authentication.framework.internal.FrameworkServiceDataHolder;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedUser;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkUtils;
import org.wso2.carbon.identity.application.common.model.ClaimConfig;
import org.wso2.carbon.identity.application.common.model.ClaimMapping;
import org.wso2.carbon.identity.application.common.model.IdPGroup;
import org.wso2.carbon.identity.application.common.model.IdentityProvider;
import org.wso2.carbon.identity.application.common.model.ServiceProvider;
import org.wso2.carbon.identity.application.mgt.ApplicationConstants;
import org.wso2.carbon.identity.base.IdentityConstants;
import org.wso2.carbon.identity.central.log.mgt.utils.LogConstants;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.identity.claim.metadata.mgt.ClaimMetadataHandler;
import org.wso2.carbon.identity.claim.metadata.mgt.exception.ClaimMetadataException;
import org.wso2.carbon.identity.core.util.IdentityCoreConstants;
import org.wso2.carbon.identity.core.util.IdentityUtil;
import org.wso2.carbon.identity.organization.management.service.exception.OrganizationManagementException;
import org.wso2.carbon.user.api.ClaimManager;
import org.wso2.carbon.user.api.RealmConfiguration;
import org.wso2.carbon.user.api.UserStoreException;
import org.wso2.carbon.user.core.UserCoreConstants;
import org.wso2.carbon.user.core.UserRealm;
import org.wso2.carbon.user.core.UserStoreManager;
import org.wso2.carbon.user.core.common.AbstractUserStoreManager;
import org.wso2.carbon.user.core.service.RealmService;
import org.wso2.carbon.user.core.util.UserCoreUtil;
import org.wso2.carbon.utils.DiagnosticLog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.apache.commons.collections.CollectionUtils.isNotEmpty;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.ADD_USER_STORE_DOMAIN_TO_GROUPS_CLAIM;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.ALLOW_USERSTORE_DOMAIN_REMOVAL_FROM_LEGACY_ROLE_CLAIM;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.AdaptiveAuthentication.ALLOW_AUTHENTICATED_SUB_UPDATE;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.Config.SEND_ONLY_LOCALLY_MAPPED_ROLES_OF_IDP;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.JSAttributes.PROP_USERNAME_UPDATED_EXTERNALLY;
import static org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants.RETURN_ROLES_IN_SAAS_APPS_IN_ID_TOKEN;
import static org.wso2.carbon.identity.core.util.IdentityUtil.getLocalGroupsClaimURI;

/**
 * Default claim handler implementation.
 */
public class DefaultClaimHandler implements ClaimHandler {

    public static final String SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE =
            FrameworkConstants.SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE;
    private static final Log log = LogFactory.getLog(DefaultClaimHandler.class);
    private static volatile DefaultClaimHandler instance;

    public static DefaultClaimHandler getInstance() {
        if (instance == null) {
            synchronized (DefaultClaimHandler.class) {
                if (instance == null) {
                    instance = new DefaultClaimHandler();
                }
            }
        }
        return instance;
    }

    @Override
    public Map<String, String> handleClaimMappings(StepConfig stepConfig,
                                                   AuthenticationContext context, Map<String, String> remoteClaims,
                                                   boolean isFederatedClaims) throws FrameworkException {

        if (log.isDebugEnabled()) {
            logInput(remoteClaims, isFederatedClaims);
        }

        ApplicationConfig appConfig = context.getSequenceConfig().getApplicationConfig();
        String spStandardDialect = getStandardDialect(context.getRequestType(), appConfig);
        context.setProperty(FrameworkConstants.SP_STANDARD_DIALECT, spStandardDialect);
        List<ClaimMapping> selectedRequestedClaims = FrameworkServiceDataHolder.getInstance()
                .getHighestPriorityClaimFilter().getFilteredClaims(context, appConfig);
        setMandatoryAndRequestedClaims(appConfig, selectedRequestedClaims);
        context.getSequenceConfig().setApplicationConfig(appConfig);

        Map<String, String> returningClaims;
        if (isFederatedClaims) {
            returningClaims = handleFederatedClaims(remoteClaims, spStandardDialect, stepConfig, context);
        } else {
            returningClaims = handleLocalClaims(spStandardDialect, stepConfig, context);
        }
        if (log.isDebugEnabled()) {
            logOutput(returningClaims, context);
        }
        return returningClaims;
    }

    /**
     * @param spStandardDialect
     * @param remoteClaims
     * @param stepConfig
     * @param context
     * @return
     * @throws FrameworkException
     */
    protected Map<String, String> handleFederatedClaims(Map<String, String> remoteClaims, String spStandardDialect,
                                                        StepConfig stepConfig, AuthenticationContext context)
            throws FrameworkException {

        ExternalIdPConfig externalIdPConfig = context.getExternalIdP();
        SequenceConfig sequenceConfig = context.getSequenceConfig();
        ClaimMapping[] idPClaimMappings = context.getExternalIdP().getClaimMappings();

        if (idPClaimMappings == null) {
            idPClaimMappings = new ClaimMapping[0];
        }

        Map<String, String> spClaimMappings = context.getSequenceConfig().getApplicationConfig().
                getClaimMappings();

        if (spClaimMappings == null) {
            spClaimMappings = new HashMap<>();
        }

        Map<String, String> carbonToStandardClaimMapping;
        Map<String, String> spRequestedClaimMappings = context.getSequenceConfig().getApplicationConfig().
                getRequestedClaimMappings();
        if (StringUtils.isNotBlank(spStandardDialect) && !StringUtils.equals(spStandardDialect, ApplicationConstants
                .LOCAL_IDP_DEFAULT_CLAIM_DIALECT)) {
            carbonToStandardClaimMapping = getCarbonToStandardDialectMapping(spStandardDialect, context,
                    spRequestedClaimMappings, context.getTenantDomain());
            spRequestedClaimMappings = mapRequestClaimsInStandardDialect(spRequestedClaimMappings,
                    carbonToStandardClaimMapping);
            context.setProperty(FrameworkConstants.SP_TO_CARBON_CLAIM_MAPPING, spRequestedClaimMappings);
        }

        ApplicationAuthenticator authenticator = stepConfig.
                getAuthenticatedAutenticator().getApplicationAuthenticator();

        boolean useDefaultIdpDialect = context.getExternalIdP().useDefaultLocalIdpDialect()
                || idPClaimMappings.length == 0;

        // When null the local claim dialect will be used.
        String idPStandardDialect = null;
        if (useDefaultIdpDialect || !useLocalClaimDialectForClaimMappings()) {
            idPStandardDialect = authenticator.getClaimDialectURI();
        }

        // Insert the runtime claims from the context. The priority is for runtime claims.
        remoteClaims.putAll(context.getRuntimeClaims());

        // This handles the roles claim of the federated user.
        List<String> federatedUserRolesUnmappedInclusive;
        // This handles the mapped roles of the federated user using for the scope validation.
        List<String> federatedUserRolesUnmappedExclusive = new ArrayList<>();
        // This handle the sp mapped roles.
        String serviceProviderMappedUserRoles;

        boolean useAppAssociatedRoles = isAppRoleResolverExists() || !CarbonConstants.ENABLE_LEGACY_AUTHZ_RUNTIME;
        // Read once: the three role claim guards below all ask the same question.
        boolean legacyFederatedClaimHandling = isLegacyFederatedClaimHandlingEnabled();
        boolean excludeSuperTenantForLegacyRolesClaim =
                MultitenantConstants.SUPER_TENANT_DOMAIN_NAME.equals(context.getTenantDomain()) &&
                Boolean.parseBoolean(IdentityUtil.getProperty(IdentityConstants.ALLOW_LEGACY_ROLE_CLAIM_BEHAVIOUR));
        boolean returnOnlyMappedLocalRoles = isReturnOnlyMappedLocalRoles();
        if (useAppAssociatedRoles && !excludeSuperTenantForLegacyRolesClaim) {
            // This handles the idp group to local role assignments in the new authz flow.
            String idpGroupClaimUri = FrameworkUtils.getEffectiveIdpGroupClaimUri(stepConfig, context);
            boolean idpGroupsExists = isIdpGroupsExistForIDP(context.getExternalIdP().getIdentityProvider());
            if (idpGroupsExists) {
                federatedUserRolesUnmappedExclusive = getAppAssociatedRolesOfFederatedUser(stepConfig, context);
                if (returnOnlyMappedLocalRoles) {
                    federatedUserRolesUnmappedInclusive = federatedUserRolesUnmappedExclusive;
                } else {
                    List<String> unmappedIDPGroups = FrameworkUtils.getUnmappedIDPGroups(externalIdPConfig,
                            remoteClaims, idpGroupClaimUri);
                    Set<String> federatedUserRolesUnmappedInclusiveSet =
                            new HashSet<>(federatedUserRolesUnmappedExclusive);
                    federatedUserRolesUnmappedInclusiveSet.addAll(unmappedIDPGroups);
                    federatedUserRolesUnmappedInclusive = new ArrayList<>(federatedUserRolesUnmappedInclusiveSet);
                }
            } else {
                if (returnOnlyMappedLocalRoles) {
                    federatedUserRolesUnmappedInclusive = new ArrayList<>();
                } else {
                    federatedUserRolesUnmappedInclusive = FrameworkUtils.getUnmappedIDPGroups(externalIdPConfig,
                            remoteClaims, idpGroupClaimUri);
                }
            }
            serviceProviderMappedUserRoles = getServiceProviderMappedUserRoles(sequenceConfig,
                    federatedUserRolesUnmappedInclusive);
        } else {
            // This handles the idp role to local role mappings in legacy authz flow.
            String idpRoleClaimUri = FrameworkUtils.getIdpRoleClaimUri(stepConfig, context);

            if (MapUtils.isEmpty(externalIdPConfig.getRoleMappings())) {
                federatedUserRolesUnmappedInclusive = getIdentityProviderMappedUserRoles(
                        externalIdPConfig, remoteClaims, idpRoleClaimUri, false);
            } else {
                federatedUserRolesUnmappedInclusive = getIdentityProviderMappedUserRoles(externalIdPConfig,
                        remoteClaims, idpRoleClaimUri, returnOnlyMappedLocalRoles);
                federatedUserRolesUnmappedExclusive = getIdentityProviderMappedUserRoles(
                        externalIdPConfig, remoteClaims, idpRoleClaimUri, true);
            }
            serviceProviderMappedUserRoles = getServiceProviderMappedUserRoles(sequenceConfig,
                    federatedUserRolesUnmappedInclusive);

            if (StringUtils.isNotBlank(idpRoleClaimUri)
                    && StringUtils.isNotBlank(serviceProviderMappedUserRoles)) {
                remoteClaims.put(idpRoleClaimUri, serviceProviderMappedUserRoles);
            }
            if (returnOnlyMappedLocalRoles && StringUtils.isBlank(serviceProviderMappedUserRoles)
                    && !legacyFederatedClaimHandling) {
                // The blank entry has no pre IS 6.0.0 equivalent, so it is left out under legacy handling.
                remoteClaims.put(idpRoleClaimUri, serviceProviderMappedUserRoles);
            }
        }

        Map<String, String> localUnfilteredClaims = new HashMap<>();
        Map<String, String> spUnfilteredClaims = new HashMap<>();
        Map<String, String> spFilteredClaims = new HashMap<>();
        Map<String, String> localUnfilteredClaimsForNullValues = new HashMap<>();

        // claim mapping from local IDP to remote IDP : local-claim-uri / idp-claim-uri

        Map<String, String> localToIdPClaimMap = null;
        Map<String, String> defaultValuesForClaims = new HashMap<>();

        loadDefaultValuesForClaims(idPClaimMappings, defaultValuesForClaims);

        if (idPStandardDialect != null || useDefaultIdpDialect) {
            localToIdPClaimMap = getLocalToIdpClaimMappingWithStandardDialect(remoteClaims, idPClaimMappings, context,
                    idPStandardDialect);
        } else if (idPClaimMappings.length > 0) {
            localToIdPClaimMap = FrameworkUtils.getClaimMappings(idPClaimMappings, true);
            if (useLocalClaimDialectForClaimMappings() && enableMergingCustomClaimMappingsWithDefaultMappings()) {
                localToIdPClaimMap = filterLocaltoIdPClaimMap(localToIdPClaimMap, remoteClaims.keySet());
                getMergedLocalIdpClaimMappings(authenticator.getClaimDialectURI(),
                        context.getTenantDomain(), localToIdPClaimMap, remoteClaims);
            }
        } else {
            log.warn("Authenticator : " + authenticator.getFriendlyName() + " does not have " +
                     "a standard dialect and IdP : " + context.getExternalIdP().getIdPName() +
                     " does not have custom claim mappings. Cannot proceed with claim mappings");
            return spFilteredClaims;
        }

        // Loop remote claims and map to local claims
        mapRemoteClaimsToLocalClaims(remoteClaims, localUnfilteredClaims, localToIdPClaimMap, defaultValuesForClaims,
                localUnfilteredClaimsForNullValues);

        // Insert the runtime claims from the context. The priority is for runtime claims.
        localUnfilteredClaims.putAll(context.getRuntimeClaims());

        if (useAppAssociatedRoles) {
            // Setting the roles claim in localUnfilteredClaims.
            // If current authenticator is OrganizationAuthenticator, role claim comes through remote claim should be
            // used and roles claim should not be overridden.
            if (!FrameworkConstants.ORGANIZATION_AUTHENTICATOR.equals(
                    stepConfig.getAuthenticatedAutenticator().getApplicationAuthenticator().getName())) {
                if (StringUtils.isNotEmpty(serviceProviderMappedUserRoles)) {
                    localUnfilteredClaims.put(FrameworkConstants.ROLES_CLAIM, serviceProviderMappedUserRoles);
                } else if (!legacyFederatedClaimHandling) {
                    // Pre IS 6.0.0 wrote no roles claim here, so the empty one is left out under legacy handling.
                    localUnfilteredClaims.put(FrameworkConstants.ROLES_CLAIM, StringUtils.EMPTY);
                }
            }
            if (CollectionUtils.isNotEmpty(federatedUserRolesUnmappedExclusive)) {
                Set<String> federatedUserRolesUnmappedInclusiveSetWithoutDomain =
                        federatedUserRolesUnmappedExclusive.stream().map(UserCoreUtil::removeDomainFromName)
                                .collect(Collectors.toSet());
                localUnfilteredClaims.put(FrameworkConstants.APP_ROLES_CLAIM,
                        String.join(FrameworkUtils.getMultiAttributeSeparator(),
                                federatedUserRolesUnmappedInclusiveSetWithoutDomain));
            }
        }

        // claim mapping from local service provider to remote service provider.
        Map<String, String> localToSPClaimMappings = mapLocalSpClaimsToRemoteSPClaims(spStandardDialect, context,
                                                                                      spClaimMappings);

        // Loop through <code>localToSPClaimMappings</code> and filter
        // <code>spUnfilteredClaims</code> and <code>spFilteredClaims</code>
        filterSPClaims(spRequestedClaimMappings, localUnfilteredClaims, spUnfilteredClaims, spFilteredClaims,
                       localToSPClaimMappings);

        localUnfilteredClaims.remove(FrameworkConstants.APP_ROLES_CLAIM);

        if (stepConfig.isSubjectAttributeStep()) {
            if (MapUtils.isNotEmpty(localUnfilteredClaimsForNullValues)) {
            /*
             Set all locally mapped unfiltered null remote claims as a property.
             This property will used to retrieve unfiltered null value claims.
             */
                context.setProperty(FrameworkConstants.UNFILTERED_LOCAL_CLAIMS_FOR_NULL_VALUES,
                        localUnfilteredClaimsForNullValues);
            }

            // set unfiltered remote claims as a property
            context.setProperty(FrameworkConstants.UNFILTERED_IDP_CLAIM_VALUES, remoteClaims);
            // set all locally mapped unfiltered remote claims as a property
            context.setProperty(FrameworkConstants.UNFILTERED_LOCAL_CLAIM_VALUES, localUnfilteredClaims);
            // set all service provider mapped unfiltered remote claims as a property
            context.setProperty(FrameworkConstants.UNFILTERED_SP_CLAIM_VALUES, spUnfilteredClaims);
        }

        if (FrameworkConstants.RequestType.CLAIM_TYPE_OPENID.equals(context.getRequestType())) {
            spFilteredClaims = spUnfilteredClaims;
        }

        // set the subject claim URI as a property
        if (stepConfig.isSubjectIdentifierStep()) {
            if (spStandardDialect != null) {
                setSubjectClaimForFederatedClaims(localUnfilteredClaims, spStandardDialect, context);
            } else {
                setSubjectClaimForFederatedClaims(spUnfilteredClaims, null, context);
            }
        }

        // Handle the IDP mapped user roles claim and app role claim.
        if (useAppAssociatedRoles) {
            if (CollectionUtils.isNotEmpty(federatedUserRolesUnmappedExclusive)) {
                // Adding identity provider mapped user roles to be used in the federated user role resolver
                // for scope validation.
                spFilteredClaims.put(FrameworkConstants.IDP_MAPPED_USER_ROLES,
                        String.join(FrameworkUtils.getMultiAttributeSeparator(), federatedUserRolesUnmappedExclusive));
            } else {
                // If current authenticator is OrganizationAuthenticator, then get the roles claim from
                // the user attributes, and set it to the identity provider mapped user roles claim.
                if (stepConfig.getAuthenticatedAutenticator().getApplicationAuthenticator()
                        .getName().equals(FrameworkConstants.ORGANIZATION_AUTHENTICATOR)) {
                    // Get roles claim from the user attributes.
                    String rolesClaim = remoteClaims.get(localToIdPClaimMap.get(FrameworkConstants.ROLES_CLAIM));
                    spFilteredClaims.put(FrameworkConstants.IDP_MAPPED_USER_ROLES, rolesClaim);
                    spFilteredClaims.put(FrameworkConstants.USER_ORGANIZATION_CLAIM, stepConfig.getAuthenticatedUser()
                            .getUserResidentOrganization());
                    localUnfilteredClaims.put(FrameworkConstants.IDP_MAPPED_USER_ROLES, rolesClaim);
                    if (CarbonConstants.ENABLE_LEGACY_AUTHZ_RUNTIME) {
                        String appRolesClaim = localToIdPClaimMap.get(FrameworkConstants.APP_ROLES_CLAIM);
                        if (StringUtils.isNotBlank(appRolesClaim)) {
                            String appRolesClaimValue = remoteClaims.get(appRolesClaim);
                            if (StringUtils.isNotBlank(appRolesClaimValue)) {
                                spFilteredClaims.putIfAbsent(appRolesClaim, appRolesClaimValue);
                            }
                        }
                    }
                } else if (!legacyFederatedClaimHandling) {
                    // The empty entry draws in the multi attribute separator, which pre IS 6.0.0 did not send.
                    spFilteredClaims.put(FrameworkConstants.IDP_MAPPED_USER_ROLES, StringUtils.EMPTY);
                }
            }
        }

        //Add multi Attributes separator with claims.it can be defined in user-mgt.xml file
        UserRealm realm = getUserRealm(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME);
        UserStoreManager userStore = getUserStoreManager(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME, realm);
        addMultiAttributeSeparatorToRequestedClaims(null, userStore, spFilteredClaims, realm);

        return spFilteredClaims;
    }

    /**
     * Map the external IDP roles to local roles.
     * If excludeUnmapped is true exclude unmapped roles.
     * Otherwise include unmapped roles as well.
     *
     * @param externalIdPConfig     External IDP config.
     * @param extAttributesValueMap External IDP attributes.
     * @param idpRoleClaimUri       IDP role claim URI.
     * @param excludeUnmapped       Whether to exclude unmapped roles.
     * @return ArrayList<string> List of identity provider mapped user roles.
     * @throws FrameworkException If an error occurred while getting identity provider mapped user roles.
     */
    protected List<String> getIdentityProviderMappedUserRoles(ExternalIdPConfig externalIdPConfig,
                                                              Map<String, String> extAttributesValueMap,
                                                              String idpRoleClaimUri,
                                                              Boolean excludeUnmapped) throws FrameworkException {

        return FrameworkUtils.getIdentityProvideMappedUserRoles(externalIdPConfig, extAttributesValueMap,
                idpRoleClaimUri, excludeUnmapped);
    }

    /**
     * Returns the app associated roles of the local user.
     *
     * @param stepConfig Step config.
     * @param context    Authentication context.
     * @return App associated roles of the local user.
     * @throws FrameworkException If an error occurred while getting app associated roles.
     */
    protected List<String> getAppAssociatedRolesOfLocalUser(StepConfig stepConfig, AuthenticationContext context)
            throws FrameworkException {

        AuthenticatedUser authenticatedUser = stepConfig.getAuthenticatedUser();
        ServiceProvider serviceProvider = context.getSequenceConfig().getApplicationConfig().getServiceProvider();
        if (serviceProvider == null) {
            return null;
        }
        // A shared user identified in the sequence holds its roles in the accessing organization.
        Optional<AuthenticatedUser> sharedUserIdentifiedInSequence =
                FrameworkUtils.getSharedUserIdentifiedInSequence(context);
        if (sharedUserIdentifiedInSequence.isPresent()) {
            authenticatedUser = getSharedUserInAccessingOrganization(authenticatedUser,
                    sharedUserIdentifiedInSequence.get());
        }
        /* If the application and user are in different tenant domains and the ReturnRolesInSaaSAppsInIDToken config
           is disabled, return an empty list. */
        if (!StringUtils.equals(serviceProvider.getTenantDomain(), authenticatedUser.getTenantDomain()) &&
                !Boolean.parseBoolean(IdentityUtil.getProperty(RETURN_ROLES_IN_SAAS_APPS_IN_ID_TOKEN))) {
            return new ArrayList<>();
        }
        String applicationId = serviceProvider.getApplicationResourceId();
        return FrameworkUtils.getAppAssociatedRolesOfLocalUser(authenticatedUser, applicationId);
    }

    /**
     * Returns the shared user identified in the sequence as a user of the organization it accesses.
     *
     * @param authenticatedUser Authenticated user.
     * @param sharedUser        Shared user identified in the sequence.
     * @return Authenticated user with the shared user id and the tenant domain of the accessing organization.
     * @throws FrameworkException If an error occurred while resolving the tenant domain of the organization.
     */
    private AuthenticatedUser getSharedUserInAccessingOrganization(AuthenticatedUser authenticatedUser,
                                                                   AuthenticatedUser sharedUser)
            throws FrameworkException {

        try {
            String accessingTenantDomain = FrameworkServiceDataHolder.getInstance().getOrganizationManager()
                    .resolveTenantDomain(sharedUser.getAccessingOrganization());
            AuthenticatedUser sharedUserInAccessingOrganization = new AuthenticatedUser(authenticatedUser);
            sharedUserInAccessingOrganization.setUserId(sharedUser.getSharedUserId());
            sharedUserInAccessingOrganization.setTenantDomain(accessingTenantDomain);
            return sharedUserInAccessingOrganization;
        } catch (OrganizationManagementException e) {
            throw new FrameworkException("Error while resolving tenant domain for organization: " +
                    sharedUser.getAccessingOrganization(), e);
        }
    }

    /**
     * Returns the app associated roles of the federated user.
     *
     * @param stepConfig Step config.
     * @param context    Authentication context.
     * @return App associated roles of the federated user.
     * @throws FrameworkException If an error occurred while getting app associated roles.
     */
    protected List<String> getAppAssociatedRolesOfFederatedUser(StepConfig stepConfig, AuthenticationContext context)
            throws FrameworkException {

        AuthenticatedUser authenticatedUser = stepConfig.getAuthenticatedUser();
        ServiceProvider serviceProvider = context.getSequenceConfig().getApplicationConfig().getServiceProvider();
        if (serviceProvider == null) {
            return null;
        }
        String applicationId = serviceProvider.getApplicationResourceId();

        // Get the IDP group claim URI.
        String idpGroupClaimUri = FrameworkUtils.getEffectiveIdpGroupClaimUri(stepConfig, context);
        // If there is no groups claim mapping, no need to proceed.
        if (StringUtils.isBlank(idpGroupClaimUri)) {
            return new ArrayList<>();
        }
        return FrameworkUtils.getAppAssociatedRolesOfFederatedUser(authenticatedUser, applicationId, idpGroupClaimUri);
    }

    /**
     * Check whether IDP group exists for the given IDP.
     *
     * @param identityProvider Identity provider.
     * @return True if IDP group exists for the given IDP.
     */
    private boolean isIdpGroupsExistForIDP(IdentityProvider identityProvider) {

        boolean idpGroupsExists = false;
        if (identityProvider != null) {
            IdPGroup[] idpGroups = identityProvider.getIdPGroupConfig();
            if (idpGroups != null && idpGroups.length > 0) {
                idpGroupsExists = true;
            }
        }
        return idpGroupsExists;
    }


    /**
     * Filter local claim mapping only if the claim value is there in the remote claim set.
     *
     * @param localToIdPClaimMap    Local to IdP claim mapping.
     * @param keySet                Claim keys of remote claim set.
     * @return  the local to idp claim mappings which comes in the remote claims.
     */
    private Map<String, String> filterLocaltoIdPClaimMap(Map<String, String> localToIdPClaimMap, Set<String> keySet) {

        return new HashMap<>(localToIdPClaimMap.entrySet().stream()
                .filter(claimMap -> keySet.contains(claimMap.getValue()))
                .collect(Collectors.toMap(Entry::getKey, Entry::getValue)));
    }

    private void setMandatoryAndRequestedClaims(ApplicationConfig appConfig,
                                                             List<ClaimMapping> selectedRequestedClaims) {


        Map<String, String> claimMappings = new HashMap<>();
        Map<String, String> requestedClaims = new HashMap<>();
        Map<String, String> mandatoryClaims = new HashMap<>();

        if (isNotEmpty(selectedRequestedClaims)) {
            selectedRequestedClaims.stream().filter(claim -> claim.getRemoteClaim() != null
                    && claim.getRemoteClaim().getClaimUri() != null).forEach(claim -> {
                if (claim.getLocalClaim() != null) {
                    setClaimsWhenLocalClaimExists(claimMappings, requestedClaims, mandatoryClaims, claim);
                } else {
                    setClaimsWhenLocalClaimNotExists(claimMappings, requestedClaims, mandatoryClaims, claim);
                }
            });
        }
        appConfig.setClaimMappings(claimMappings);
        appConfig.setRequestedClaims(requestedClaims);
        appConfig.setMandatoryClaims(mandatoryClaims);

        if (LoggerUtils.isDiagnosticLogsEnabled()) {
            Map<String, Object> params = new HashMap<>();
            params.put(FrameworkConstants.LogConstants.SERVICE_PROVIDER, appConfig.getApplicationName());
            Optional.ofNullable(requestedClaims.entrySet()).ifPresent(entries -> {
                List<String> claimsList = entries.stream().map(Entry::getKey).collect(Collectors.toList());
                params.put(FrameworkConstants.LogConstants.REQUESTED_CLAIMS, claimsList);
            });
            Optional.ofNullable(mandatoryClaims.entrySet()).ifPresent(entries -> {
                List<String> claimsList = entries.stream().map(Entry::getKey).collect(Collectors.toList());
                params.put(FrameworkConstants.LogConstants.MANDATORY_CLAIMS, claimsList);
            });
            if (LoggerUtils.isDiagnosticLogsEnabled()) {
                LoggerUtils.triggerDiagnosticLogEvent(new DiagnosticLog.DiagnosticLogBuilder(
                        FrameworkConstants.LogConstants.AUTHENTICATION_FRAMEWORK,
                        FrameworkConstants.LogConstants.ActionIDs.HANDLE_CLAIM_MAPPING)
                        .inputParam(LogConstants.InputKeys.APPLICATION_NAME, appConfig.getApplicationName())
                        .resultMessage("Handling service provider requested claims.")
                        .logDetailLevel(DiagnosticLog.LogDetailLevel.APPLICATION)
                        .resultStatus(DiagnosticLog.ResultStatus.SUCCESS));
            }
        }
    }

    private void setClaimsWhenLocalClaimNotExists(Map<String, String> claimMappings,
                                                  Map<String, String> requestedClaims,
                                                  Map<String, String> mandatoryClaims, ClaimMapping claim) {

        claimMappings.put(claim.getRemoteClaim().getClaimUri(), null);
        if (claim.isRequested()) {
            requestedClaims.put(claim.getRemoteClaim().getClaimUri(), null);
        }
        if (claim.isMandatory()) {
            mandatoryClaims.put(claim.getRemoteClaim().getClaimUri(), null);
        }
    }

    private void setClaimsWhenLocalClaimExists(Map<String, String> claimMappings, Map<String, String> requestedClaims,
                                               Map<String, String> mandatoryClaims, ClaimMapping claim) {

        claimMappings.put(claim.getRemoteClaim().getClaimUri(), claim
                .getLocalClaim().getClaimUri());
        if (claim.isRequested()) {
            requestedClaims.put(claim.getRemoteClaim().getClaimUri(), claim
                    .getLocalClaim().getClaimUri());
        }
        if (claim.isMandatory()) {
            mandatoryClaims.put(claim.getRemoteClaim().getClaimUri(), claim
                    .getLocalClaim().getClaimUri());
        }
    }

    private void filterSPClaims(Map<String, String> spRequestedClaimMappings, Map<String, String> localUnfilteredClaims,
                                Map<String, String> spUnfilteredClaims, Map<String, String> spFilteredClaims,
                                Map<String, String> localToSPClaimMappings) {

        localToSPClaimMappings.entrySet().stream().filter(entry -> StringUtils.isNotBlank(localUnfilteredClaims.
                get(entry.getKey()))).forEach(entry -> {
                    spUnfilteredClaims.put(entry.getValue(), localUnfilteredClaims.get(entry.getKey()));
                    // Add service provider requested claims to the filtered claims.
                    if (StringUtils.isNotBlank(spRequestedClaimMappings.get(entry.getValue()))) {
                        spFilteredClaims.put(entry.getValue(), localUnfilteredClaims.get(entry.getKey()));
                    }
                });

    }

    private Map<String, String> mapLocalSpClaimsToRemoteSPClaims(String spStandardDialect,
                                                                 AuthenticationContext context,
                                                                 Map<String, String> spClaimMappings)
            throws FrameworkException {
        Map<String, String> localToSPClaimMappings = null;

        if (spStandardDialect != null) {
            // passing null for keySet argument to get all claim mappings,
            // since we don't know required claim mappings in advance
            // Key:value -> carbon_dialect:standard_dialect
            try {
                localToSPClaimMappings = getClaimMappings(spStandardDialect, null,
                                                          context.getTenantDomain(), true);
            } catch (Exception e) {
                throw new FrameworkException("Error occurred while getting all claim mappings from " +
                                             spStandardDialect + " dialect to " +
                                             ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT + " dialect for " +
                                             context.getTenantDomain() + " to handle federated claims", e);
            }
        } else if (!spClaimMappings.isEmpty()) {
            localToSPClaimMappings = FrameworkUtils.getLocalToSPClaimMappings(spClaimMappings);
        } else { // no standard dialect and no custom claim mappings
            throw new AssertionError("Authenticator Error! Authenticator does not have a " +
                                     "standard dialect and no custom claim mappings defined for IdP");
        }
        return localToSPClaimMappings;
    }

    private void mapRemoteClaimsToLocalClaims(Map<String, String> remoteClaims,
                                              Map<String, String> localUnfilteredClaims,
                                              Map<String, String> localToIdPClaimMap,
                                              Map<String, String> defaultValuesForClaims,
                                              Map<String, String> localUnfilteredClaimsForNullValues) {
        for (Entry<String, String> entry : localToIdPClaimMap.entrySet()) {
            String localClaimURI = entry.getKey();
            String claimValue = remoteClaims.get(localToIdPClaimMap.get(localClaimURI));
            if (StringUtils.isEmpty(claimValue)) {
                claimValue = defaultValuesForClaims.get(localClaimURI);
            }
            if (!StringUtils.isEmpty(claimValue)) {
                localUnfilteredClaims.put(localClaimURI, claimValue);
            } else {
                if (log.isDebugEnabled()) {
                    log.debug("Claim " + localClaimURI + " has null value or blank.");
                }
                localUnfilteredClaimsForNullValues.put(localClaimURI, claimValue);
            }
        }
    }

    /**
     * Combine the Idp claim mapping with the default mapping.
     *
     * @param idPStandardDialect    Standard Idp dialect URI.
     * @param tenantDomain          tenant domain.
     * @param localToIdPClaimMap    default local to idp claim mapping.
     * @param remoteClaims          Claims from idp.
     * @return combined claim mappings.
     * @throws FrameworkException   If an exception occurred in combining the idp claims with default claims.
     */
    private Map<String, String> getMergedLocalIdpClaimMappings(String idPStandardDialect, String tenantDomain,
                                                                Map<String, String> localToIdPClaimMap,
                                                                Map<String, String> remoteClaims) throws
            FrameworkException {

        if (idPStandardDialect == null) {
            idPStandardDialect = ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT;
        }
        try {
            Map<String, String> localToIdpClaimMappingWithStandardDialect =
                    getClaimMappings(idPStandardDialect, remoteClaims.keySet(),
                            tenantDomain, true);
            localToIdPClaimMap.putAll(localToIdpClaimMappingWithStandardDialect.entrySet().stream()
                    .filter(x -> !localToIdPClaimMap.containsKey(x.getKey()))
                    .collect(Collectors.toMap(Entry::getKey, Entry::getValue)));

            return localToIdPClaimMap;
        } catch (FrameworkException e) {
            throw new FrameworkException("Error occurred while getting all claim mappings from " +
                    idPStandardDialect + " dialect for " +
                    tenantDomain + " to handle federated claims", e);
        }
    }

    private Map<String, String> getLocalToIdpClaimMappingWithStandardDialect(Map<String, String> remoteClaims,
                                                                             ClaimMapping[] idPClaimMappings,
                                                                             AuthenticationContext context,
                                                                             String idPStandardDialect)
            throws FrameworkException {
        Map<String, String> localToIdPClaimMap;
        if (idPStandardDialect == null) {
            idPStandardDialect = ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT;
        }

        try {
            localToIdPClaimMap = getClaimMappings(idPStandardDialect,
                                                  remoteClaims.keySet(), context.getTenantDomain(), true);
        } catch (Exception e) {
            throw new FrameworkException("Error occurred while getting claim mappings for " +
                                         "received remote claims from " +
                                         idPStandardDialect + " dialect to " +
                                         ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT + " dialect for " +
                                         context.getTenantDomain() + " to handle federated claims", e);
        }
        // adding remote claims with default values also to the key set because they may not come from the federated IdP
        localToIdPClaimMap.putAll(Arrays.stream(idPClaimMappings).filter(claimMapping -> StringUtils.
                isNotBlank(claimMapping.getDefaultValue()) && !localToIdPClaimMap.containsKey(claimMapping.
                getLocalClaim().getClaimUri())).collect(Collectors.toMap(claimMapping -> claimMapping.getLocalClaim().
                getClaimUri(), ClaimMapping::getDefaultValue)));

        return localToIdPClaimMap;
    }

    private void loadDefaultValuesForClaims(ClaimMapping[] idPClaimMappings,
                                            Map<String, String> defaultValuesForClaims) {

        defaultValuesForClaims.putAll(Arrays.asList(idPClaimMappings).stream().filter(claimMapping -> StringUtils.
                isNotBlank(claimMapping.getDefaultValue())).collect(Collectors.toMap(claimMapping -> claimMapping.
                getLocalClaim().getClaimUri(), claimMapping -> claimMapping.getDefaultValue())));
    }

    /**
     * @param sequenceConfig         Sequence config.
     * @param locallyMappedUserRoles String of user roles mapped according to Service Provider role mappings
     *                               seperated by the multi attribute separator
     * @return String of user roles mapped according to Service Provider role mappings.
     */
    protected String getServiceProviderMappedUserRoles(SequenceConfig sequenceConfig,
                                                       List<String> locallyMappedUserRoles) {

        return DefaultSequenceHandlerUtils.getServiceProviderMappedUserRoles(sequenceConfig, locallyMappedUserRoles);
    }


    /**
     * @param context
     * @return
     * @throws FrameworkException
     */
    protected Map<String, String> handleLocalClaims(String spStandardDialect,
                                                    StepConfig stepConfig,
                                                    AuthenticationContext context)
            throws FrameworkException {

        ApplicationConfig appConfig = context.getSequenceConfig().getApplicationConfig();

        Map<String, String> spToLocalClaimMappings = appConfig.getClaimMappings();
        if (spToLocalClaimMappings == null) {
            spToLocalClaimMappings = new HashMap<>();
        }

        Map<String, String> carbonToStandardClaimMapping;
        Map<String, String> requestedClaimMappings = appConfig.getRequestedClaimMappings();
        if (requestedClaimMappings == null) {
            requestedClaimMappings = new HashMap<>();
        }

        AuthenticatedUser authenticatedUser = getAuthenticatedUser(stepConfig, context);

        String tenantDomain = authenticatedUser.getTenantDomain();
        String authenticatedUserId = null;
        try {
           authenticatedUserId = authenticatedUser.getUserId();
        } catch (UserIdNotFoundException e) {
            throw new FrameworkException("User ID not available for user: " +
                    authenticatedUser.getLoggableMaskedUserId(), e);
        }

        Optional<AuthenticatedUser> sharedUserIdentifiedInSequence =
                FrameworkUtils.getSharedUserIdentifiedInSequence(context);
        if (sharedUserIdentifiedInSequence.isPresent()) {
            try {
                tenantDomain = FrameworkServiceDataHolder.getInstance().getOrganizationManager()
                        .resolveTenantDomain(sharedUserIdentifiedInSequence.get().getAccessingOrganization());
                authenticatedUserId = sharedUserIdentifiedInSequence.get().getSharedUserId();
            } catch (OrganizationManagementException e) {
                throw new FrameworkException("Error while resolving tenant domain for organization: " +
                        sharedUserIdentifiedInSequence.get().getAccessingOrganization(), e);
            }
        }

        UserRealm realm = getUserRealm(tenantDomain);

        if (realm == null) {
            log.warn("No valid tenant domain provider. No claims returned back");
            return new HashMap<>();
        }

        ClaimManager claimManager = getClaimManager(tenantDomain, realm);

        AbstractUserStoreManager userStore = getUserStoreManager(tenantDomain, realm);

        // key:value -> carbon_dialect:claim_value
        Map<String, String> allLocalClaims;

        // If default dialect -> all non-null user claims
        // If custom dialect -> all non-null user claims that have been mapped to custom claims
        // key:value -> sp_dialect:claim_value
        Map<String, String> allSPMappedClaims = new HashMap<>();

        // Requested claims only
        // key:value -> sp_dialect:claim_value
        Map<String, String> spRequestedClaims = new HashMap<>();

        // Retrieve all non-null user claim values against local claim uris.
        allLocalClaims = retrieveAllNunNullUserClaimValues(authenticatedUser, claimManager,
                authenticatedUserId, userStore);

        boolean useAppAssociatedRoles = isAppRoleResolverExists() || !CarbonConstants.ENABLE_LEGACY_AUTHZ_RUNTIME;
        boolean isRoleClaimRequested = (requestedClaimMappings.get(FrameworkConstants.ROLES_CLAIM) != null);
        boolean isAppRoleClaimRequested = (requestedClaimMappings.get(FrameworkConstants.APP_ROLES_CLAIM) != null);
        if (useAppAssociatedRoles && (isRoleClaimRequested || isAppRoleClaimRequested)) {
            // Handle the role claim and app role claim for app associated roles.
            String rolesClaimURI = getLocalGroupsClaimURI();
            List<String> appAssociatedRoles = getAppAssociatedRolesOfLocalUser(stepConfig, context);
            if (CollectionUtils.isNotEmpty(appAssociatedRoles)) {
                if (isRoleClaimRequested) {
                    allLocalClaims.put(rolesClaimURI, String.join(FrameworkUtils.getMultiAttributeSeparator(),
                            appAssociatedRoles));
                }
                if (isAppRoleClaimRequested) {
                    List<String> appAssociatedRolesWithoutDomain = appAssociatedRoles.stream()
                            .map(UserCoreUtil::removeDomainFromName)
                            .collect(Collectors.toList());;
                    allLocalClaims.put(FrameworkConstants.APP_ROLES_CLAIM, String.join(FrameworkUtils
                            .getMultiAttributeSeparator(), appAssociatedRolesWithoutDomain));
                }
            } else {
                if (isRoleClaimRequested && !Boolean.parseBoolean(IdentityUtil.getProperty(
                        IdentityConstants.ALLOW_LEGACY_ROLE_CLAIM_BEHAVIOUR))) {
                    allLocalClaims.put(rolesClaimURI, String.join(FrameworkUtils.getMultiAttributeSeparator(),
                            StringUtils.EMPTY));
                }
                if (isAppRoleClaimRequested) {
                    allLocalClaims.put(FrameworkConstants.APP_ROLES_CLAIM, String.join(FrameworkUtils
                            .getMultiAttributeSeparator(), StringUtils.EMPTY));
                }
            }
        }

        // Insert the runtime claims from the context. The priority is for runtime claims.
        allLocalClaims.putAll(context.getRuntimeClaims());

        handleRoleClaim(context, allLocalClaims);

        handleGroupClaim(context, allLocalClaims);

        // if standard dialect get all claim mappings from standard dialect to carbon dialect
        spToLocalClaimMappings = getStandardDialectToCarbonMapping(spStandardDialect, context, spToLocalClaimMappings,
                tenantDomain);
        if (StringUtils.isNotBlank(spStandardDialect) && (!StringUtils.equals(spStandardDialect, ApplicationConstants
                .LOCAL_IDP_DEFAULT_CLAIM_DIALECT))) {
            carbonToStandardClaimMapping = getCarbonToStandardDialectMapping(spStandardDialect, context,
                    spToLocalClaimMappings, tenantDomain);
            requestedClaimMappings = mapRequestClaimsInStandardDialect(requestedClaimMappings,
                    carbonToStandardClaimMapping);
            context.setProperty(FrameworkConstants.SP_TO_CARBON_CLAIM_MAPPING, requestedClaimMappings);
        }

        mapSPClaimsAndFilterRequestedClaims(spToLocalClaimMappings, requestedClaimMappings, allLocalClaims,
                                            allSPMappedClaims, spRequestedClaims);
        if (stepConfig == null || stepConfig.isSubjectAttributeStep()) {
            context.setProperty(FrameworkConstants.UNFILTERED_LOCAL_CLAIM_VALUES, allLocalClaims);
            context.setProperty(FrameworkConstants.UNFILTERED_SP_CLAIM_VALUES, allSPMappedClaims);
        }

        if (stepConfig == null || stepConfig.isSubjectIdentifierStep()) {
            if (spStandardDialect != null) {
                setSubjectClaimForLocalClaims(authenticatedUser, userStore, allLocalClaims, spStandardDialect, context);
            } else {
                setSubjectClaimForLocalClaims(authenticatedUser, userStore, allSPMappedClaims, null, context);
            }
        }

        if (FrameworkConstants.RequestType.CLAIM_TYPE_OPENID.equals(context.getRequestType())) {
            spRequestedClaims = allSPMappedClaims;
        }

        /*
        * This is a custom change added to pass 'MultipleAttributeSeparator' attribute value to other components,
        * since we can't get the logged in user in some situations.
        *
        * Following components affected from this change -
        * org.wso2.carbon.identity.application.authentication.endpoint
        * org.wso2.carbon.identity.provider
        * org.wso2.carbon.identity.oauth
        * org.wso2.carbon.identity.oauth.endpoint
        * org.wso2.carbon.identity.sso.saml
        *
        * TODO: Should use Map<String, List<String>> in future for claim mapping
        * */
        addMultiAttributeSeparatorToRequestedClaims(authenticatedUser, userStore, spRequestedClaims, realm);

        return spRequestedClaims;
    }

    private Map<String, String> mapRequestClaimsInStandardDialect(Map<String, String> requestedClaimMappings,
                                                                  Map<String, String> carbonToStandardClaimMapping) {

        if (MapUtils.isEmpty(requestedClaimMappings)) {
            return new HashMap<>();
        }

        return requestedClaimMappings.values().stream()
                .distinct()
                .filter(mapping -> StringUtils.
                isNotBlank(carbonToStandardClaimMapping.get(mapping)))
                .collect(Collectors.toMap(carbonToStandardClaimMapping::get, Function.identity()));
    }

    private void addMultiAttributeSeparatorToRequestedClaims(AuthenticatedUser authenticatedUser,
                                                             org.wso2.carbon.user.core.UserStoreManager userStore,
                                                             Map<String, String> spRequestedClaims, UserRealm realm)
            throws FrameworkException {

        if (!spRequestedClaims.isEmpty()) {
            if (authenticatedUser != null && StringUtils.isNotBlank(authenticatedUser.getUserStoreDomain())) {
                try {
                    userStore = realm.getUserStoreManager()
                            .getSecondaryUserStoreManager(authenticatedUser.getUserStoreDomain());
                } catch (org.wso2.carbon.user.core.UserStoreException e) {
                    throw new FrameworkException("Error while retrieving the user store manager", e);
                }
            }
            RealmConfiguration realmConfiguration = userStore.getRealmConfiguration();

            String claimSeparator = realmConfiguration.getUserStoreProperty(IdentityCoreConstants
                    .MULTI_ATTRIBUTE_SEPARATOR);
            if (StringUtils.isNotBlank(claimSeparator)) {
                spRequestedClaims.putIfAbsent(IdentityCoreConstants.MULTI_ATTRIBUTE_SEPARATOR, claimSeparator);
            }
        }
    }

    private void mapSPClaimsAndFilterRequestedClaims(Map<String, String> spToLocalClaimMappings,
                                                     Map<String, String> requestedClaimMappings,
                                                     Map<String, String> allLocalClaims,
                                                     Map<String, String> allSPMappedClaims,
                                                     Map<String, String> spRequestedClaims) {

        spToLocalClaimMappings.entrySet().stream().filter(entry -> StringUtils.isNotBlank(allLocalClaims.get(entry.
                getValue()))).forEach(entry -> {
                    allSPMappedClaims.put(entry.getKey(), allLocalClaims.get(entry.getValue()));
                    if (requestedClaimMappings.get(entry.getKey()) != null) {
                        spRequestedClaims.put(entry.getKey(), allLocalClaims.get(entry.getValue()));
                    }
                }
        );

    }

    private Map<String, String> getStandardDialectToCarbonMapping(String spStandardDialect,
                                                                 AuthenticationContext context,
                                                                 Map<String, String> spToLocalClaimMappings,
                                                                 String tenantDomain) throws FrameworkException {
        if (spStandardDialect != null) {
            try {
                spToLocalClaimMappings = getClaimMappings(spStandardDialect, null,
                                                          context.getTenantDomain(), false);
            } catch (Exception e) {
                throw new FrameworkException("Error occurred while getting all claim mappings from " +
                                             spStandardDialect + " dialect to " +
                                             ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT + " dialect for " +
                                             tenantDomain + " to handle local claims", e);
            }
        }
        return spToLocalClaimMappings;
    }

    private Map<String, String> getCarbonToStandardDialectMapping(String spStandardDialect,
                                                                  AuthenticationContext context,
                                                                  Map<String, String> spToLocalClaimMappings,
                                                                  String tenantDomain) throws FrameworkException {
        if (spStandardDialect != null) {
            try {
                spToLocalClaimMappings = getClaimMappings(spStandardDialect, null,
                        context.getTenantDomain(), true);
            } catch (Exception e) {
                throw new FrameworkException("Error occurred while getting all claim mappings from " +
                        ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT + " dialect to " +
                         spStandardDialect + " dialect for " + tenantDomain + " to handle local claims", e);
            }
        }
        return spToLocalClaimMappings;
    }

    /**
     * Returns all non-null claim values of the provided user.
     *
     * @param authenticatedUser     AuthenticatedUser object representing the user who is authenticated.
     * @param claimManager          Claim manager.
     * @param authenticatedUserId   Authenticated user ID that should be used to resolve the claim values.
     *                              This value will be different to the value returned with AuthenticatedUser.getUserId
     *                              in shared user direct login to sub-organzation flows.
     *                              In such flows AuthenticatedUser.getUserId returns resident user ID and this param
     *                              should contain the shared user ID.
     * @param userStore             User store used to resolve the claims.
     * @return                      Map containing claims.
     * @throws FrameworkException   If an exception occurred while resolving claim values.
     */
    private Map<String, String> retrieveAllNunNullUserClaimValues(AuthenticatedUser authenticatedUser,
            ClaimManager claimManager, String authenticatedUserId, AbstractUserStoreManager userStore)
            throws FrameworkException {

        String tenantDomain = authenticatedUser.getTenantDomain();

        Map<String, String> allLocalClaims = new HashMap<>();
        try {

            org.wso2.carbon.user.api.ClaimMapping[] claimMappings = claimManager
                    .getAllClaimMappings(ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT);
            List<String> localClaimURIs = new ArrayList<>();
            for (org.wso2.carbon.user.api.ClaimMapping mapping : claimMappings) {
                String claimURI = mapping.getClaim().getClaimUri();
                localClaimURIs.add(claimURI);
            }
            allLocalClaims = userStore.getUserClaimValuesWithID(authenticatedUserId,
                    localClaimURIs.toArray(new String[0]), null);

            if (allLocalClaims == null) {
                return new HashMap<>();
            }
        } catch (UserStoreException e) {
            if (e.getMessage().contains("UserNotFound")) {
                if (log.isDebugEnabled()) {
                    log.debug("User " + authenticatedUser.getLoggableUserId() + " not found in user store");
                }
            } else {
                throw new FrameworkException("Error occurred while getting all user claims for " +
                        authenticatedUser.getLoggableUserId() + " in " + tenantDomain, e);
            }
        }
        return allLocalClaims;
    }

    private AbstractUserStoreManager getUserStoreManager(String tenantDomain, UserRealm realm) throws
            FrameworkException {
        AbstractUserStoreManager userStore;
        try {
            userStore = (AbstractUserStoreManager) realm.getUserStoreManager();
        } catch (UserStoreException e) {
            throw new FrameworkException("Error occurred while retrieving the UserStoreManager " +
                    "from Realm for " + tenantDomain + " to handle local claims", e);
        }
        return userStore;
    }

    private ClaimManager getClaimManager(String tenantDomain, UserRealm realm) throws FrameworkException {
        ClaimManager claimManager = null;
        try {
            claimManager = realm.getClaimManager();
        } catch (UserStoreException e) {
            throw new FrameworkException("Error occurred while retrieving the ClaimManager " +
                                         "from Realm for " + tenantDomain + " to handle local claims", e);
        }
        return claimManager;
    }

    private UserRealm getUserRealm(String tenantDomain) throws FrameworkException {
        UserRealm realm;
        try {
            RealmService realmService = FrameworkServiceDataHolder.getInstance().getRealmService();
            int tenantId = realmService.getTenantManager().getTenantId(tenantDomain);

            realm = (UserRealm) realmService.getTenantUserRealm(tenantId);
        } catch (UserStoreException e) {
            throw new FrameworkException("Error occurred while retrieving the Realm for " +
                                         tenantDomain + " to handle local claims", e);
        }
        return realm;
    }

    private AuthenticatedUser getAuthenticatedUser(StepConfig stepConfig, AuthenticationContext context) {

        AuthenticatedUser authenticatedUser;
        if (stepConfig != null) {
            // Calling from StepBasedSequenceHandler.
            authenticatedUser = stepConfig.getAuthenticatedUser();
            if (log.isDebugEnabled()) {
                log.debug("Authenticated user found from step config.");
            }
        } else {
            // Calling from RequestPathBasedSequenceHandler.
            authenticatedUser = context.getSequenceConfig().getAuthenticatedUser();
            if (log.isDebugEnabled()) {
                log.debug("Authenticated user found from authentication context.");
            }
        }
        return authenticatedUser;
    }

    /**
     * Set federated subject's SP Subject Claim URI as a property
     */
    private void setSubjectClaimForFederatedClaims(Map<String, String> attributesMap,
                                                   String spStandardDialect,
                                                   AuthenticationContext context) {

        String subjectURI = context.getSequenceConfig().getApplicationConfig().getSubjectClaimUri();
        if (subjectURI != null && !subjectURI.isEmpty()) {
            if (spStandardDialect != null) {
                setSubjectClaim(null, null, attributesMap, spStandardDialect, context);
                if (context.getProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE) == null) {
                    log.warn("Subject claim could not be found amongst locally mapped " +
                             "unfiltered remote claims");
                }
            } else {
                setSubjectClaim(null, null, attributesMap, null, context);
                if (context.getProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE) == null) {
                    log.warn("Subject claim could not be found amongst service provider mapped " +
                             "unfiltered remote claims");
                }
            }
        }
    }

    /**
     * Set federated subject's SP Subject Claim URI as a property
     */
    private void setSubjectClaimForLocalClaims(AuthenticatedUser authenticatedUser,
                                               AbstractUserStoreManager userStore,
                                               Map<String, String> attributesMap,
                                               String spStandardDialect,
                                               AuthenticationContext context) {

        String subjectURI = context.getSequenceConfig().getApplicationConfig().getSubjectClaimUri();
        if (subjectURI != null && !subjectURI.isEmpty()) {
            if (spStandardDialect != null) {
                setSubjectClaim(authenticatedUser, userStore, attributesMap, spStandardDialect, context);
                if (context.getProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE) == null) {
                    log.warn("Subject claim could not be found amongst unfiltered local claims");
                }
            } else {
                setSubjectClaim(authenticatedUser, userStore, attributesMap, null, context);
                if (context.getProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE) == null) {
                    log.warn("Subject claim could not be found amongst service provider mapped " +
                             "unfiltered local claims");
                }
            }
        }
    }

    /**
     * Set authenticated user's SP Subject Claim URI as a property
     */
    private void setSubjectClaim(AuthenticatedUser authenticatedUser, AbstractUserStoreManager userStore,
                                 Map<String, String> attributesMap, String spStandardDialect,
                                 AuthenticationContext context) {

        String subjectURI = context.getSequenceConfig().getApplicationConfig().getSubjectClaimUri();
        ApplicationConfig applicationConfig = context.getSequenceConfig().getApplicationConfig();
        ServiceProvider serviceProvider = applicationConfig.getServiceProvider();
        ClaimConfig claimConfig = serviceProvider.getClaimConfig();
        boolean isLocalClaimDialect = claimConfig.isLocalClaimDialect();
        Map<String, String> spToLocalClaimMappings = applicationConfig.getClaimMappings();
        if (subjectURI != null) {

            if (!isLocalClaimDialect && spStandardDialect != null) {
                if (spToLocalClaimMappings != null) {
                    subjectURI = spToLocalClaimMappings.get(subjectURI);
                }
            }

            if (attributesMap.get(subjectURI) != null) {
                context.setProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE, attributesMap.get(subjectURI));
                if (log.isDebugEnabled()) {
                    log.debug("Setting \'ServiceProviderSubjectClaimValue\' property value from " +
                            "attribute map " + attributesMap.get(subjectURI));
                }
            } else {
                log.debug("Subject claim not found among attributes");
            }

            // if federated case return
            if (authenticatedUser == null || userStore == null || authenticatedUser.isFederatedUser()) {
                if (log.isDebugEnabled()) {
                    log.debug("User id or user store \'NULL\'. Possibly federated case");
                }
                return;
            }

            // standard dialect
            if (spStandardDialect != null) {
                setSubjectClaimForStandardDialect(authenticatedUser, userStore, context, subjectURI);
            }
        }
    }

    private void setSubjectClaimForStandardDialect(AuthenticatedUser authenticatedUser,
                                                   AbstractUserStoreManager userStore,
                                                   AuthenticationContext context, String subjectURI) {
        try {
            String authenticatedUserId = authenticatedUser.getUserId();
            Optional<AuthenticatedUser> sharedUserIdentifiedInSequence =
                    FrameworkUtils.getSharedUserIdentifiedInSequence(context);
            /*
             * If the user is a shared user, accessing org's user store will be resolved, and we need to search using
             * shared user id.
            */
            if (sharedUserIdentifiedInSequence.isPresent()) {
                authenticatedUserId = sharedUserIdentifiedInSequence.get().getSharedUserId();
            }
            String value = userStore.getUserClaimValueWithID(authenticatedUserId, subjectURI, null);
            if (value != null) {
                /*
                 * For shared user login flows, returned ID token should contain the user id of the resident user if
                 * the "sub" claim is configured to be the user ID. So the shared user ID resolved above should be
                 * replaced with the actual user ID (ID of the resident user). For any other claims we can return the
                 * value set at the relevant shared user profile.
                 */
                if (sharedUserIdentifiedInSequence.isPresent() && FrameworkConstants.USER_ID_CLAIM.equals(subjectURI)) {
                    value = authenticatedUser.getUserId();
                }
                context.setProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE, value);
                if (log.isDebugEnabled()) {
                    log.debug("Setting \'ServiceProviderSubjectClaimValue\' property value " +
                              "from user store " + value);
                }
            } else {
                if (log.isDebugEnabled()) {
                    log.debug("Subject claim for " + authenticatedUser.getLoggableUserId()
                            + " not found in user store");
                }
            }
            if (Boolean.parseBoolean(IdentityUtil.getProperty(ALLOW_AUTHENTICATED_SUB_UPDATE)) &&
                    Boolean.parseBoolean((String) context.getProperty(PROP_USERNAME_UPDATED_EXTERNALLY))) {
                /*
                 If the username is updated externally, we will update the authenticated user identifier with the
                 username. This support is provided initially for adaptive scripts. If any other places needs to
                 update the subject identifier externally from username, we can use the same property.
                */
                context.setProperty(SERVICE_PROVIDER_SUBJECT_CLAIM_VALUE, authenticatedUser.getUserName());
            }
        } catch (UserStoreException e) {
            log.error("Error occurred while retrieving " + subjectURI + " claim value for user "
                            + authenticatedUser.getLoggableUserId(), e);
        } catch (UserIdNotFoundException e) {
            log.error("User id is not available for user: " + authenticatedUser.getLoggableMaskedUserId(), e);
        }
    }

    /**
     * @param otherDialect
     * @param keySet
     * @param tenantDomain
     * @param useLocalDialectAsKey
     * @return
     * @throws FrameworkException
     */
    private Map<String, String> getClaimMappings(String otherDialect, Set<String> keySet,
                                                 String tenantDomain, boolean useLocalDialectAsKey)
            throws FrameworkException {

        Map<String, String> claimMapping = null;
        try {
            claimMapping = ClaimMetadataHandler.getInstance()
                    .getMappingsMapFromOtherDialectToCarbon(otherDialect, keySet, tenantDomain,
                                                            useLocalDialectAsKey);
        } catch (ClaimMetadataException e) {
            throw new FrameworkException("Error while loading mappings.", e);
        }

        if (claimMapping == null) {
            claimMapping = new HashMap<>();
        }

        return claimMapping;
    }

    /**
     * Returns the claim dialect URI based on the client type
     *
     * @param clientType
     * @param appConfig
     * @return standard dialect -> SP uses standard dialect; carbon or other
     * null -> SP uses custom dialect
     */
    protected String getStandardDialect(String clientType, ApplicationConfig appConfig) {

        Map<String, String> claimMappings = appConfig.getClaimMappings();
        if (FrameworkConstants.RequestType.CLAIM_TYPE_OIDC.equals(clientType)) {
            return "http://wso2.org/oidc/claim";
        } else if (FrameworkConstants.RequestType.CLAIM_TYPE_STS.equals(clientType)) {
            return "http://schemas.xmlsoap.org/ws/2005/05/identity";
        } else if (FrameworkConstants.RequestType.CLAIM_TYPE_OPENID.equals(clientType)) {
            return "http://axschema.org";
        } else if (FrameworkConstants.RequestType.CLAIM_TYPE_SCIM.equals(clientType)) {
            return "urn:scim:schemas:core:1.0";
        } else if (FrameworkConstants.RequestType.CLAIM_TYPE_WSO2.equals(clientType)) {
            return ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT;
        } else if (claimMappings == null || claimMappings.isEmpty()) {
            return ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT;
        } else {
            boolean isAtLeastOneNotEqual = false;
            for (Map.Entry<String, String> entry : claimMappings.entrySet()) {
                if (!entry.getKey().equals(entry.getValue())) {
                    isAtLeastOneNotEqual = true;
                    break;
                }
            }
            if (!isAtLeastOneNotEqual) {
                return ApplicationConstants.LOCAL_IDP_DEFAULT_CLAIM_DIALECT;
            }
        }
        return null;
    }

    private void logInput(Map<String, String> remoteClaims, boolean isFederatedClaims) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        if (remoteClaims != null) {
            for (Map.Entry<String, String> entry : remoteClaims.entrySet()) {
                sb.append(entry.getKey());
                sb.append(":");
                sb.append(entry.getValue());
                sb.append(",");
            }
        }
        sb.append("]");
        log.debug("Executing claim handler. isFederatedClaims = " + isFederatedClaims +
                  " and remote claims = " + sb.toString());
    }

    private void logOutput(Map<String, String> returningClaims, AuthenticationContext context) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (Map.Entry<String, String> entry : returningClaims.entrySet()) {
            sb.append(entry.getKey());
            sb.append(":");
            sb.append(entry.getValue());
            sb.append(",");
        }
        sb.append("]");
        log.debug("Returning claims from claim handler = " + sb.toString());
        Map<String, String> claimsProperty = (Map<String, String>)
                context.getProperty(FrameworkConstants.UNFILTERED_IDP_CLAIM_VALUES);
        if (claimsProperty != null) {
            sb = new StringBuilder();
            sb.append("[");
            for (Map.Entry<String, String> entry : claimsProperty.entrySet()) {
                sb.append(entry.getKey());
                sb.append(":");
                sb.append(entry.getValue());
                sb.append(",");
            }
            sb.append("]");
        }
        log.debug(FrameworkConstants.UNFILTERED_IDP_CLAIM_VALUES +
                  " map property set to " + sb.toString());
        claimsProperty = (Map<String, String>)
                context.getProperty(FrameworkConstants.UNFILTERED_LOCAL_CLAIM_VALUES);
        if (claimsProperty != null) {
            sb = new StringBuilder();
            sb.append("[");
            for (Map.Entry<String, String> entry : claimsProperty.entrySet()) {
                sb.append(entry.getKey());
                sb.append(":");
                sb.append(entry.getValue());
                sb.append(",");
            }
            sb.append("]");
        }
        log.debug(FrameworkConstants.UNFILTERED_LOCAL_CLAIM_VALUES +
                  " map property set to " + sb.toString());
        claimsProperty = (Map<String, String>)
                context.getProperty(FrameworkConstants.UNFILTERED_SP_CLAIM_VALUES);
        if (claimsProperty != null) {
            sb = new StringBuilder();
            sb.append("[");
            for (Map.Entry<String, String> entry : claimsProperty.entrySet()) {
                sb.append(entry.getKey());
                sb.append(":");
                sb.append(entry.getValue());
                sb.append(",");
            }
            sb.append("]");
        }
        log.debug(FrameworkConstants.UNFILTERED_SP_CLAIM_VALUES +
                  " map property set to " + sb.toString());
    }

    /**
     * Checks if a configuration is available indicating to use the local claim
     * dialect instead of the federated authenticator's dialect when a custom dialect
     * claim mapping is used.
     *
     * @return True if local claim dialect should be used.
     */
    private boolean useLocalClaimDialectForClaimMappings() {

        return FileBasedConfigurationBuilder.getInstance().isCustomClaimMappingsForAuthenticatorsAllowed();
    }

    /**
     * Whether the federated claims are handled the way releases before IS 6.0.0 handled them. Reads
     * {@code EnableLegacyFederatedClaimHandling} alone; the deprecated {@code AllowSPRequestedFedClaimsOnly}
     * has no say over it.
     *
     * @return true only when {@code EnableLegacyFederatedClaimHandling} is turned on.
     */
    private static boolean isLegacyFederatedClaimHandlingEnabled() {

        return Boolean.parseBoolean(
                IdentityUtil.getProperty(FrameworkConstants.CONFIG_ENABLE_LEGACY_FEDERATED_CLAIM_HANDLING));
    }

    /**
     * Checks if a configuration is available indicating to combine the custom claim
     * dialect with the federated authenticator's dialect when a custom dialect
     * claim mapping is used.
     *
     * @return True if both need to be combined.
     */
    private boolean enableMergingCustomClaimMappingsWithDefaultMappings() {

        return FileBasedConfigurationBuilder.getInstance()
                .isMergingCustomClaimMappingsWithDefaultClaimMappingsAllowed();
    }

    /**
     * Specially handle role claim values.
     *
     * @param context Authentication context.
     * @param mappedAttrs Mapped claim attributes.
     */
    private void handleRoleClaim(AuthenticationContext context, Map<String, String> mappedAttrs) {

        SequenceConfig sequenceConfig = context.getSequenceConfig();
        removeUserStoreDomainFromClaim(sequenceConfig, mappedAttrs, getLocalGroupsClaimURI());
        if (Boolean.parseBoolean(IdentityUtil.getProperty(ALLOW_USERSTORE_DOMAIN_REMOVAL_FROM_LEGACY_ROLE_CLAIM))
                && IdentityUtil.isGroupsVsRolesSeparationImprovementsEnabled()
                && IdentityUtil.isShowLegacyRoleClaimOnGroupRoleSeparationEnabled()) {
            removeUserStoreDomainFromClaim(sequenceConfig, mappedAttrs, UserCoreConstants.ROLE_CLAIM);
        }
    }

    /**
     * Remove the user store domain from the values of the given claim, keeping the hybrid domains intact.
     *
     * @param sequenceConfig Sequence configuration.
     * @param mappedAttrs    Mapped claim attributes.
     * @param claimURI       Claim URI of which the values should be domain free.
     */
    private void removeUserStoreDomainFromClaim(SequenceConfig sequenceConfig, Map<String, String> mappedAttrs,
                                                String claimURI) {

        String claimValue = mappedAttrs.get(claimURI);
        if (StringUtils.isBlank(claimValue) || !isRemoveUserDomainInRole(sequenceConfig)) {
            return;
        }
        String[] names = claimValue.split(Pattern.quote(FrameworkUtils.getMultiAttributeSeparator()));
        mappedAttrs.put(claimURI, FrameworkUtils.removeDomainFromNamesExcludeHybrid(Arrays.asList(names)));
    }

    /**
     * Specially handle group claim values.
     *
     * @param context Authentication context.
     * @param mappedAttrs Mapped claim attributes.
     */
    private void handleGroupClaim(AuthenticationContext context, Map<String, String> mappedAttrs) {

        if (!IdentityUtil.isGroupsVsRolesSeparationImprovementsEnabled() ||
                !Boolean.parseBoolean(IdentityUtil.getProperty(ADD_USER_STORE_DOMAIN_TO_GROUPS_CLAIM))) {
            if (log.isDebugEnabled()) {
                log.debug("Appending user store for groups claim is skipped: feature disabled or property not set.");
            }
            return;
        }

        if (!mappedAttrs.containsKey(UserCoreConstants.USER_STORE_GROUPS_CLAIM) ||
                context.getLastAuthenticatedUser() == null) {
            return;
        }

        String userStoreDomain = context.getLastAuthenticatedUser().getUserStoreDomain();
        if (IdentityUtil.getPrimaryDomainName().equals(userStoreDomain)) {
            return;
        }
        String domainPrefix = userStoreDomain + "/";
        String multiAttributeSeparator = FrameworkUtils.getMultiAttributeSeparator(userStoreDomain);
        String[] groups = mappedAttrs.get(UserCoreConstants.USER_STORE_GROUPS_CLAIM).split(multiAttributeSeparator);

        List<String> groupList = Arrays.stream(groups).filter(group -> !group.trim().isEmpty())
                .map(group -> domainPrefix + group).collect(Collectors.toList());
        mappedAttrs.put(UserCoreConstants.USER_STORE_GROUPS_CLAIM, String.join(multiAttributeSeparator, groupList));
        if (log.isDebugEnabled()) {
            log.debug("Updated group claim with user store domain prefix for user: " +
                    context.getLastAuthenticatedUser().getLoggableMaskedUserId() + ", domain: " + userStoreDomain);
        }
    }

    /**
     * Resolve if the user is JIT provisioned based on the IdP type claim.
     *
     * @param allLocalClaims All local claims of the current authenticated user.
     * @return True if the user is JIT provisioned.
     */
    private boolean isUserJITProvisioned(Map<String, String> allLocalClaims) {

        if (allLocalClaims == null || allLocalClaims.isEmpty()) {
            return false;
        }
        return allLocalClaims.entrySet().stream()
                .anyMatch(entry -> entry.getKey().equals(FrameworkConstants.IDP_TYPE_CLAIM)
                        && !FrameworkConstants.JSAttributes.JS_LOCAL_IDP.equalsIgnoreCase(entry.getValue()));
    }

    private static boolean isRemoveUserDomainInRole(SequenceConfig sequenceConfig) {

        return !sequenceConfig.getApplicationConfig().getServiceProvider().getLocalAndOutBoundAuthenticationConfig().
                isUseUserstoreDomainInRoles();
    }

    /**
     * Check whether the app role resolver implementation exists.
     *
     * @return True if the app role resolver exists.
     */
    private boolean isAppRoleResolverExists() {

        ApplicationRolesResolver appRolesResolver = FrameworkServiceDataHolder.getInstance()
                .getHighestPriorityApplicationRolesResolver();
        return (appRolesResolver != null);
    }

    /**
     * Checks whether only locally mapped roles should be returned for the IDP.
     *
     * @return true if only locally mapped roles should be returned, false otherwise.
     */
    private boolean isReturnOnlyMappedLocalRoles() {

        return Boolean.parseBoolean(IdentityUtil.getProperty(SEND_ONLY_LOCALLY_MAPPED_ROLES_OF_IDP));
    }
}

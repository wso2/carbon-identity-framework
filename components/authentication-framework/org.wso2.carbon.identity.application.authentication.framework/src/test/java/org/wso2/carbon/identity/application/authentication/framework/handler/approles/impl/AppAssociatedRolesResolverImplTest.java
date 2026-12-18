/*
 * Copyright (c) 2025-2026, WSO2 LLC. (http://www.wso2.com).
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

package org.wso2.carbon.identity.application.authentication.framework.handler.approles.impl;

import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.application.authentication.framework.handler.approles.exception.ApplicationRolesException;
import org.wso2.carbon.identity.application.authentication.framework.internal.FrameworkServiceDataHolder;
import org.wso2.carbon.identity.application.authentication.framework.model.AuthenticatedUser;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkUtils;
import org.wso2.carbon.identity.application.common.model.ClaimMapping;
import org.wso2.carbon.identity.application.common.model.IdPGroup;
import org.wso2.carbon.identity.application.common.model.IdentityProvider;
import org.wso2.carbon.identity.application.common.model.RoleV2;
import org.wso2.carbon.identity.application.mgt.ApplicationManagementService;
import org.wso2.carbon.identity.core.util.IdentityTenantUtil;
import org.wso2.carbon.identity.organization.management.service.OrganizationManager;
import org.wso2.carbon.identity.organization.management.service.exception.OrganizationManagementException;
import org.wso2.carbon.identity.role.v2.mgt.core.RoleManagementService;
import org.wso2.carbon.identity.role.v2.mgt.core.model.Role;
import org.wso2.carbon.user.api.UserRealm;
import org.wso2.carbon.user.core.common.AbstractUserStoreManager;
import org.wso2.carbon.user.core.service.RealmService;
import org.wso2.carbon.user.core.util.UserCoreUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;
import static org.wso2.carbon.identity.application.authentication.framework.handler.approles.constant.AppRolesConstants.ErrorMessages.ERROR_CODE_RETRIEVING_ORG_ID;

/**
 * Unit tests for {@link AppAssociatedRolesResolverImpl}.
 */
public class AppAssociatedRolesResolverImplTest {

    private final String applicationId = "testApp";
    private final String tenantDomain = "testTenant";
    private final String appTenantDomain = "appTenant";
    private final String idpGroupClaimURI = "testIdPGroupClaimURI1";
    private final AppAssociatedRolesResolverImpl resolver = new AppAssociatedRolesResolverImpl();

    private AutoCloseable closeable;

    @Mock
    private IdentityProvider identityProvider;
    @Mock
    private RoleManagementService roleManagementService;
    @Mock
    private ApplicationManagementService applicationManagementService;
    @Mock
    private OrganizationManager organizationManager;
    @Mock
    private FrameworkServiceDataHolder frameworkServiceDataHolderInstance;
    @Mock
    private RealmService realmService;
    @Mock
    private UserRealm userRealm;
    @Mock
    private AbstractUserStoreManager abstractUserStoreManager;

    private MockedStatic<FrameworkServiceDataHolder> frameworkServiceDataHolderMock;
    private MockedStatic<FrameworkUtils> frameworkUtilsMock;
    private MockedStatic<UserCoreUtil> userCoreUtilMock;
    private MockedStatic<IdentityTenantUtil> identityTenantUtilMock;

    @BeforeClass
    public void setup() throws Exception {

        closeable = MockitoAnnotations.openMocks(this);

        frameworkServiceDataHolderMock = mockStatic(FrameworkServiceDataHolder.class);
        frameworkUtilsMock = mockStatic(FrameworkUtils.class);
        userCoreUtilMock = mockStatic(UserCoreUtil.class);
        identityTenantUtilMock = mockStatic(IdentityTenantUtil.class);

        frameworkUtilsMock.when(FrameworkUtils::getIdpGroupClaimValueSeparator).thenReturn(",");
        frameworkServiceDataHolderMock.when(FrameworkServiceDataHolder::getInstance)
                .thenReturn(frameworkServiceDataHolderInstance);

        when(frameworkServiceDataHolderInstance.getRoleManagementServiceV2()).thenReturn(roleManagementService);
        when(frameworkServiceDataHolderInstance.getApplicationManagementService()).thenReturn(
                applicationManagementService);

        userCoreUtilMock.when(UserCoreUtil::getRealmService).thenReturn(realmService);
        identityTenantUtilMock.when(() -> IdentityTenantUtil.getTenantId(tenantDomain)).thenReturn(1);
        when(realmService.getTenantUserRealm(1)).thenReturn(userRealm);
        when(userRealm.getUserStoreManager()).thenReturn(abstractUserStoreManager);
        when(abstractUserStoreManager.getGroupListOfUser(anyString(), isNull(), isNull()))
                .thenReturn(Collections.emptyList());
        when(roleManagementService.getRoleIdListOfGroups(anyList(), anyString()))
                .thenReturn(Collections.emptyList());
    }

    @AfterClass
    public void tearDown() throws Exception {

        if (frameworkServiceDataHolderMock != null) {
            frameworkServiceDataHolderMock.close();
        }
        if (frameworkUtilsMock != null) {
            frameworkUtilsMock.close();
        }
        if (userCoreUtilMock != null) {
            userCoreUtilMock.close();
        }
        if (identityTenantUtilMock != null) {
            identityTenantUtilMock.close();
        }
        closeable.close();
    }

    @AfterMethod
    public void resetMocks() {

        reset(organizationManager);
    }

    @Test
    public void testGetAppAssociatedRolesOfFederatedUserForIdPGroupFiltering() throws Exception {

        Map<ClaimMapping, String> userAttributes = generateTestFederatedUserAttributes();
        IdPGroup[] idpGroups = generateTestIdPGroupListForIdPConfiguration(2);
        List<RoleV2> appRoles = generateTestRoleListForAppAssociation(2);

        when(identityProvider.getIdPGroupConfig()).thenReturn(idpGroups);
        when(roleManagementService.getRoleIdListOfIdpGroups(Arrays.asList("idpGroupId1", "idpGroupId2"),
                tenantDomain))
                .thenReturn(Arrays.asList("roleId1", "roleId2"));
        when(applicationManagementService.getAssociatedRolesOfApplication(applicationId, tenantDomain))
                .thenReturn(appRoles);

        String[] resolvedRoles = resolver.getAppAssociatedRolesOfFederatedUser(
                userAttributes, identityProvider, applicationId, idpGroupClaimURI, tenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/role1", "Internal/role2"});
    }

    @Test
    public void testGetAppAssociatedRolesOfFederatedUserForAppRoleFiltering() throws Exception {

        Map<ClaimMapping, String> userAttributes = generateTestFederatedUserAttributes();
        IdPGroup[] idpGroups = generateTestIdPGroupListForIdPConfiguration(3);
        List<RoleV2> appRoles = generateTestRoleListForAppAssociation(1);

        when(identityProvider.getIdPGroupConfig()).thenReturn(idpGroups);
        when(roleManagementService.getRoleIdListOfIdpGroups(
                Arrays.asList("idpGroupId1", "idpGroupId2", "idpGroupId3"), tenantDomain))
                .thenReturn(Arrays.asList("roleId1", "roleId2"));
        when(applicationManagementService.getAssociatedRolesOfApplication(applicationId, tenantDomain))
                .thenReturn(appRoles);

        String[] resolvedRoles = resolver.getAppAssociatedRolesOfFederatedUser(
                userAttributes, identityProvider, applicationId, idpGroupClaimURI, tenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/role1"});
    }

    @Test(expectedExceptions = ApplicationRolesException.class)
    public void testGetAppAssociatedRolesOfLocalUserWithNullUser() throws Exception {

        resolver.getAppAssociatedRolesOfLocalUser(null, applicationId, appTenantDomain);
    }

    @Test
    public void testGetAppAssociatedRolesOfLocalUserWithSameTenantDomain() throws Exception {

        List<RoleV2> appRoles = generateTestRoleListForAppAssociation(2);
        when(roleManagementService.getRoleIdListOfUser("userId1", tenantDomain))
                .thenReturn(Arrays.asList("roleId1", "roleId2"));
        when(applicationManagementService.getAssociatedRolesOfApplication(applicationId, tenantDomain))
                .thenReturn(appRoles);

        AuthenticatedUser user = createLocalAuthenticatedUser("userId1", tenantDomain);
        String[] resolvedRoles = resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, tenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/role1", "Internal/role2"});
    }

    @Test
    public void testGetAppAssociatedRolesOfLocalUserOrgLogin() throws Exception {

        when(frameworkServiceDataHolderInstance.getOrganizationManager()).thenReturn(organizationManager);
        when(organizationManager.resolveOrganizationId(appTenantDomain)).thenReturn("appOrgId");
        when(organizationManager.resolveOrganizationId(tenantDomain)).thenReturn("userOrgId");
        when(applicationManagementService.getSharedAppId(applicationId, "appOrgId", "userOrgId"))
                .thenReturn("sharedAppId");

        RoleV2 sharedRole = new RoleV2();
        sharedRole.setId("sharedRoleId1");
        sharedRole.setName("sharedRole1");
        when(applicationManagementService.getAssociatedRolesOfApplication("sharedAppId", tenantDomain))
                .thenReturn(Collections.singletonList(sharedRole));
        when(roleManagementService.getRoleIdListOfUser("userId1", tenantDomain))
                .thenReturn(Collections.singletonList("sharedRoleId1"));

        AuthenticatedUser user = createLocalAuthenticatedUser("userId1", tenantDomain);
        String[] resolvedRoles = resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, appTenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/sharedRole1"});
    }

    @Test
    public void testGetAppAssociatedRolesOfLocalUserOrgLoginNoMatchingRoles() throws Exception {

        when(frameworkServiceDataHolderInstance.getOrganizationManager()).thenReturn(organizationManager);
        when(organizationManager.resolveOrganizationId(appTenantDomain)).thenReturn("appOrgId");
        when(organizationManager.resolveOrganizationId(tenantDomain)).thenReturn("userOrgId");
        when(applicationManagementService.getSharedAppId(applicationId, "appOrgId", "userOrgId"))
                .thenReturn("sharedAppId");

        List<RoleV2> sharedAppRoles = generateTestRoleListForAppAssociation(2);
        when(applicationManagementService.getAssociatedRolesOfApplication("sharedAppId", tenantDomain))
                .thenReturn(sharedAppRoles);
        when(roleManagementService.getRoleIdListOfUser("userId1", tenantDomain))
                .thenReturn(Collections.emptyList());

        AuthenticatedUser user = createLocalAuthenticatedUser("userId1", tenantDomain);
        String[] resolvedRoles = resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, appTenantDomain);

        assertTrue(resolvedRoles.length == 0);
    }

    @Test
    public void testGetAppAssociatedRolesOfLocalUserOrgLoginException() throws Exception {

        when(frameworkServiceDataHolderInstance.getOrganizationManager()).thenReturn(organizationManager);
        when(organizationManager.resolveOrganizationId(appTenantDomain))
                .thenThrow(new OrganizationManagementException("Error resolving org ID"));
        when(roleManagementService.getRoleIdListOfUser("userId1", tenantDomain))
                .thenReturn(Arrays.asList("roleId1", "roleId2"));

        AuthenticatedUser user = createLocalAuthenticatedUser("userId1", tenantDomain);
        try {
            resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, appTenantDomain);
            fail("Expected ApplicationRolesException was not thrown.");
        } catch (ApplicationRolesException e) {
            assertEquals(e.getErrorCode(), ERROR_CODE_RETRIEVING_ORG_ID.getCode());
        }
    }

    @Test
    public void testGetAppAssociatedRolesOfLocalUserLegacySaasApp() throws Exception {

        when(frameworkServiceDataHolderInstance.getOrganizationManager()).thenReturn(organizationManager);
        when(organizationManager.resolveOrganizationId(appTenantDomain)).thenReturn("appOrgId");
        when(organizationManager.resolveOrganizationId(tenantDomain)).thenReturn("userOrgId");
        // Legacy SaaS: no shared app in user's tenant.
        when(applicationManagementService.getSharedAppId(applicationId, "appOrgId", "userOrgId"))
                .thenReturn(null);

        List<RoleV2> appRoles = generateTestRoleListForAppAssociation(2);
        when(applicationManagementService.getAssociatedRolesOfApplication(applicationId, tenantDomain))
                .thenReturn(appRoles);
        when(roleManagementService.getRoleIdListOfUser("userId1", tenantDomain))
                .thenReturn(Arrays.asList("roleId1", "roleId2"));

        AuthenticatedUser user = createLocalAuthenticatedUser("userId1", tenantDomain);
        String[] resolvedRoles = resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, appTenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/role1", "Internal/role2"});
    }

    @Test
    public void testGetAppAssociatedRolesOfSharedUserIncludesSharedAppRoles() throws Exception {

        AuthenticatedUser user = mockSharedUserAccessingSharedOrg();
        when(applicationManagementService.getSharedAppId(applicationId, "appOrgId", "subOrgId"))
                .thenReturn("sharedAppId");
        // Roles of the shared app: the shared copy of the main app role and an organization created role.
        when(applicationManagementService.getAssociatedRolesOfApplication("sharedAppId", "subOrgTenant"))
                .thenReturn(generateTestRoleListForAppAssociation(2));

        String[] resolvedRoles = resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, appTenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/role1", "Internal/role2"});
    }

    @Test
    public void testGetAppAssociatedRolesOfSharedUserWithoutSharedApp() throws Exception {

        AuthenticatedUser user = mockSharedUserAccessingSharedOrg();
        when(applicationManagementService.getSharedAppId(applicationId, "appOrgId", "subOrgId")).thenReturn(null);
        // Without a shared app, the main app roles are mapped to their shared roles in the organization.
        Map<String, String> mainRoleToSharedRole = new HashMap<>();
        mainRoleToSharedRole.put("mainRoleId1", "roleId1");
        when(roleManagementService.getMainRoleToSharedRoleMappingsBySubOrg(
                Collections.singletonList("mainRoleId1"), "subOrgTenant")).thenReturn(mainRoleToSharedRole);
        Role sharedRole = new Role();
        sharedRole.setId("roleId1");
        sharedRole.setName("role1");
        when(roleManagementService.getRole("roleId1", "subOrgTenant")).thenReturn(sharedRole);

        String[] resolvedRoles = resolver.getAppAssociatedRolesOfLocalUser(user, applicationId, appTenantDomain);

        assertEquals(resolvedRoles, new String[]{"Internal/role1"});
    }

    /**
     * Mock a parent organization user accessing the organization the user is shared with (organization switch),
     * holding the shared copy of a main app role and an organization created role.
     */
    private AuthenticatedUser mockSharedUserAccessingSharedOrg() throws Exception {

        when(frameworkServiceDataHolderInstance.getOrganizationManager()).thenReturn(organizationManager);
        when(organizationManager.resolveTenantDomain("subOrgId")).thenReturn("subOrgTenant");
        when(organizationManager.resolveOrganizationId(appTenantDomain)).thenReturn("appOrgId");
        when(organizationManager.resolveOrganizationId("subOrgTenant")).thenReturn("subOrgId");
        identityTenantUtilMock.when(() -> IdentityTenantUtil.getTenantId("subOrgTenant")).thenReturn(1);
        when(roleManagementService.getRoleIdListOfUser("sharedUserId", "subOrgTenant"))
                .thenReturn(Arrays.asList("roleId1", "roleId2"));
        RoleV2 mainRole = new RoleV2();
        mainRole.setId("mainRoleId1");
        mainRole.setName("role1");
        when(applicationManagementService.getAssociatedRolesOfApplication(applicationId, appTenantDomain))
                .thenReturn(new ArrayList<>(Collections.singletonList(mainRole)));

        AuthenticatedUser user = createLocalAuthenticatedUser("rootUserId", appTenantDomain);
        user.setSharedUserId("sharedUserId");
        user.setAccessingOrganization("subOrgId");
        user.setUserSharedOrganizationId("subOrgId");
        return user;
    }

    private AuthenticatedUser createLocalAuthenticatedUser(String userId, String userTenantDomain) {

        AuthenticatedUser user = new AuthenticatedUser();
        user.setUserId(userId);
        user.setTenantDomain(userTenantDomain);
        user.setFederatedUser(false);
        return user;
    }

    private Map<ClaimMapping, String> generateTestFederatedUserAttributes() {

        Map<ClaimMapping, String> attributes = new HashMap<>();
        attributes.put(ClaimMapping.build("claim1", "claim1", null, false), "value1");
        attributes.put(ClaimMapping.build(idpGroupClaimURI, idpGroupClaimURI, null, false),
                "idpGroup1,idpGroup2,idpGroup3");
        return attributes;
    }

    private IdPGroup[] generateTestIdPGroupListForIdPConfiguration(int count) {

        IdPGroup[] idPGroups = new IdPGroup[count];

        for (int i = 0; i < count; i++) {
            IdPGroup idPGroup = new IdPGroup();
            idPGroup.setIdpGroupId("idpGroupId" + (i + 1));
            idPGroup.setIdpGroupName("idpGroup" + (i + 1));
            idPGroups[i] = idPGroup;
        }
        return idPGroups;
    }

    private List<RoleV2> generateTestRoleListForAppAssociation(int count) {

        List<RoleV2> roles = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            RoleV2 role = new RoleV2();
            role.setId("roleId" + (i + 1));
            role.setName("role" + (i + 1));
            roles.add(role);
        }
        return roles;
    }
}

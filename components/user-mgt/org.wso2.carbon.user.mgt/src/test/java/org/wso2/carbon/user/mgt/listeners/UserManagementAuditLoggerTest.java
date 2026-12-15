/*
 * Copyright (c) 2026, Choreo Labs LLC. (https://choreolabs.com).
 *
 * Choreo Labs licenses this file to you under the Apache License,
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

package org.wso2.carbon.user.mgt.listeners;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.impl.Jdk14Logger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.CarbonConstants;
import org.wso2.carbon.base.CarbonBaseConstants;
import org.wso2.carbon.context.PrivilegedCarbonContext;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.user.api.RealmConfiguration;
import org.wso2.carbon.user.core.UserStoreManager;
import org.wso2.carbon.user.mgt.listeners.utils.ListenerUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * Tests the Update-Users-of-Role audit logs written by {@link UserManagementAuditLogger}.
 */
public class UserManagementAuditLoggerTest {

    private static final String ROLE_NAME = "role1";
    private static final String INTERNAL_ROLE_NAME = "Internal/role2";
    private static final String DATA_PREFIX = " Data=";
    private static final String OUTCOME_PREFIX = " Outcome=";

    private final List<String> auditMessages = new ArrayList<>();
    private java.util.logging.Logger auditLogger;
    private Handler auditHandler;
    private UserManagementAuditLogger auditLoggerListener;
    private UserStoreManager userStoreManager;
    private boolean originalMaskingConfig;

    @BeforeClass
    public void init() {

        System.setProperty(CarbonBaseConstants.CARBON_HOME, ".");
        Log audit = CarbonConstants.AUDIT_LOG;
        Assert.assertTrue(audit instanceof Jdk14Logger,
                "Unexpected audit logger implementation: " + audit.getClass().getName());
        auditLogger = ((Jdk14Logger) audit).getLogger();
    }

    @BeforeMethod
    public void initMethod() {

        auditMessages.clear();
        auditHandler = new Handler() {
            @Override
            public void publish(LogRecord logRecord) {

                auditMessages.add(logRecord.getMessage());
            }

            @Override
            public void flush() {

                // Nothing to flush. Messages are kept in memory.
            }

            @Override
            public void close() {

                // Nothing to release.
            }
        };
        auditLogger.addHandler(auditHandler);
        originalMaskingConfig = LoggerUtils.isLogMaskingEnable;
        LoggerUtils.isLogMaskingEnable = false;

        auditLoggerListener = spy(UserManagementAuditLogger.class);
        when(auditLoggerListener.isEnable()).thenReturn(true);

        RealmConfiguration realmConfiguration = mock(RealmConfiguration.class);
        userStoreManager = mock(UserStoreManager.class);
        when(userStoreManager.getRealmConfiguration()).thenReturn(realmConfiguration);
    }

    @AfterMethod
    public void tearDown() {

        auditLogger.removeHandler(auditHandler);
        LoggerUtils.isLogMaskingEnable = originalMaskingConfig;
        PrivilegedCarbonContext.getThreadLocalCarbonContext().setUserId(null);
    }

    @DataProvider(name = "roleNames")
    public Object[][] roleNames() {

        return new Object[][]{{ROLE_NAME, false}, {INTERNAL_ROLE_NAME, true}};
    }

    @Test(dataProvider = "roleNames")
    public void testAddAndRemoveUsersInOneRequest(String roleName, boolean internalRole) {

        boolean result = updateUserListOfRole(roleName, internalRole, new String[]{"user1"},
                new String[]{"user2", "user3"});

        Assert.assertTrue(result);
        JSONObject data = getOnlyAuditData(roleName);
        Assert.assertFalse(data.has(ListenerUtils.USERS_FIELD));
        assertUsers(data, ListenerUtils.NEW_USERS, "user2", "user3");
        assertUsers(data, ListenerUtils.DELETED_USERS, "user1");
    }

    @Test(dataProvider = "roleNames")
    public void testAddUsersOnly(String roleName, boolean internalRole) {

        Assert.assertTrue(updateUserListOfRole(roleName, internalRole, null, new String[]{"user1", "user2"}));

        JSONObject data = getOnlyAuditData(roleName);
        Assert.assertFalse(data.has(ListenerUtils.USERS_FIELD));
        assertUsers(data, ListenerUtils.NEW_USERS, "user1", "user2");
        Assert.assertFalse(data.has(ListenerUtils.DELETED_USERS));
    }

    @Test(dataProvider = "roleNames")
    public void testRemoveUsersOnly(String roleName, boolean internalRole) {

        Assert.assertTrue(updateUserListOfRole(roleName, internalRole, new String[]{"user1"}, new String[0]));

        JSONObject data = getOnlyAuditData(roleName);
        Assert.assertFalse(data.has(ListenerUtils.USERS_FIELD));
        assertUsers(data, ListenerUtils.DELETED_USERS, "user1");
        Assert.assertFalse(data.has(ListenerUtils.NEW_USERS));
    }

    @DataProvider(name = "emptyUserLists")
    public Object[][] emptyUserLists() {

        return new Object[][]{
                {null, null, false}, {new String[0], new String[0], false}, {null, new String[0], false},
                {null, null, true}, {new String[0], new String[0], true}, {new String[0], null, true}
        };
    }

    @Test(dataProvider = "emptyUserLists")
    public void testEmptyUserLists(String[] deletedUsers, String[] newUsers, boolean internalRole) {

        String roleName = internalRole ? INTERNAL_ROLE_NAME : ROLE_NAME;
        Assert.assertTrue(updateUserListOfRole(roleName, internalRole, deletedUsers, newUsers));

        JSONObject data = getOnlyAuditData(roleName);
        Assert.assertFalse(data.has(ListenerUtils.USERS_FIELD));
        Assert.assertFalse(data.has(ListenerUtils.NEW_USERS));
        Assert.assertFalse(data.has(ListenerUtils.DELETED_USERS));
    }

    @Test(dataProvider = "roleNames")
    public void testUserNamesAreMasked(String roleName, boolean internalRole) {

        LoggerUtils.isLogMaskingEnable = true;
        PrivilegedCarbonContext.getThreadLocalCarbonContext().setUserId("initiator-id");

        Assert.assertTrue(updateUserListOfRole(roleName, internalRole, new String[]{"user1"},
                new String[]{"user2"}));

        JSONObject data = getOnlyAuditData(roleName);
        String maskedUser1 = LoggerUtils.getMaskedContent("user1");
        String maskedUser2 = LoggerUtils.getMaskedContent("user2");
        Assert.assertNotEquals(maskedUser1, "user1");
        Assert.assertFalse(data.has(ListenerUtils.USERS_FIELD));
        assertUsers(data, ListenerUtils.NEW_USERS, maskedUser2);
        assertUsers(data, ListenerUtils.DELETED_USERS, maskedUser1);
    }

    @Test(dataProvider = "roleNames")
    public void testListenerDisabled(String roleName, boolean internalRole) {

        when(auditLoggerListener.isEnable()).thenReturn(false);

        Assert.assertTrue(updateUserListOfRole(roleName, internalRole, new String[]{"user1"},
                new String[]{"user2"}));
        Assert.assertTrue(auditMessages.isEmpty(), "No audit log is expected when the listener is disabled.");
    }

    private boolean updateUserListOfRole(String roleName, boolean internalRole, String[] deletedUsers,
                                         String[] newUsers) {

        if (internalRole) {
            return auditLoggerListener.doPostUpdateUserListOfInternalRole(roleName, deletedUsers, newUsers,
                    userStoreManager);
        }
        return auditLoggerListener.doPostUpdateUserListOfRole(roleName, deletedUsers, newUsers, userStoreManager);
    }

    private JSONObject getOnlyAuditData(String expectedTarget) {

        Assert.assertEquals(auditMessages.size(), 1, "Expected exactly one audit log: " + auditMessages);
        String message = auditMessages.get(0);
        Assert.assertTrue(message.contains(ListenerUtils.ACTION + "=" + ListenerUtils.UPDATE_USERS_OF_ROLE_ACTION
                + " "), message);
        Assert.assertTrue(message.contains(ListenerUtils.TARGET + "=" + expectedTarget + " "), message);
        Assert.assertTrue(message.endsWith(OUTCOME_PREFIX + "Success"), message);
        int start = message.indexOf(DATA_PREFIX) + DATA_PREFIX.length();
        int end = message.lastIndexOf(OUTCOME_PREFIX);
        return new JSONObject(message.substring(start, end));
    }

    private void assertUsers(JSONObject data, String key, String... expectedUsers) {

        Assert.assertTrue(data.has(key), "Missing key '" + key + "' in " + data);
        JSONArray users = data.getJSONArray(key);
        List<Object> actualUsers = new ArrayList<>();
        for (int i = 0; i < users.length(); i++) {
            actualUsers.add(users.get(i));
        }
        Assert.assertEquals(actualUsers, java.util.Arrays.asList((Object[]) expectedUsers), "Key: " + key);
    }
}

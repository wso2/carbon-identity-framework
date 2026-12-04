/*
 * Copyright (c) 2025, WSO2 LLC. (http://www.wso2.com).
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

package org.wso2.carbon.user.mgt.listeners;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.WriterAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import org.mockito.MockedStatic;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.identity.core.context.IdentityContext;
import org.wso2.carbon.identity.core.context.model.Flow;
import org.wso2.carbon.identity.event.IdentityEventConfigBuilder;
import org.wso2.carbon.user.api.RealmConfiguration;
import org.wso2.carbon.user.core.UserCoreConstants;
import org.wso2.carbon.user.core.common.AbstractUserStoreManager;
import org.wso2.carbon.user.mgt.listeners.utils.ListenerUtils;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;

public class UserManagementAuditLoggerTest {

    private static final Pattern DATA_JSON_PATTERN = Pattern.compile("Data=(\\{.*\\}) Outcome=");

    private UserManagementAuditLogger auditLogger;
    private Logger auditLog;
    private ByteArrayOutputStream logOutput;
    private Appender appender;
    private String originalCarbonHome;

    @BeforeMethod
    public void setUp() {
        // Destroy the current identity context to avoid Flow being already set
        originalCarbonHome = System.getProperty("carbon.home");
        configureCarbonHome();
        auditLogger = new UserManagementAuditLogger();
        auditLog = (Logger) LogManager.getLogger("AUDIT_LOG");
        logOutput = new ByteArrayOutputStream();
        Writer writer = new PrintWriter(logOutput);
        LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
        Configuration config = ctx.getConfiguration();
        PatternLayout layout = PatternLayout.newBuilder().withConfiguration(config).build();
        appender = WriterAppender.newBuilder().setName("testAuditAppender").setTarget(writer)
                .setLayout(layout).setConfiguration(config).build();
        appender.start();
        auditLog.addAppender(appender);
    }

    @AfterMethod
    public void tearDown() {
        // Destroy the current identity context after each test
        IdentityContext.destroyCurrentContext();
        if (originalCarbonHome == null) {
            System.clearProperty("carbon.home");
        } else {
            System.setProperty("carbon.home", originalCarbonHome);
        }
        if (auditLog != null && appender != null) {
            auditLog.removeAppender(appender);
            appender.stop();
        }
    }

    @DataProvider(name = "passwordUpdateFlowData")
    public Object[][] passwordUpdateFlowData() {
        return new Object[][]{
                {Flow.InitiatingPersona.USER, ListenerUtils.CHANGE_PASSWORD_BY_USER_ACTION},
                {Flow.InitiatingPersona.ADMIN, ListenerUtils.CHANGE_PASSWORD_BY_ADMIN_ACTION},
                {Flow.InitiatingPersona.APPLICATION, ListenerUtils.CHANGE_PASSWORD_BY_ADMIN_ACTION}
        };
    }

    @Test(dataProvider = "passwordUpdateFlowData")
    public void testGetPasswordUpdateAuditMessageAction(Flow.InitiatingPersona persona, String expectedAction) {

        configureCarbonHome();
        IdentityContext.getThreadLocalIdentityContext().enterFlow(new Flow.CredentialFlowBuilder()
                .name(Flow.Name.CREDENTIAL_RESET)
                .initiatingPersona(persona)
                .credentialType(Flow.CredentialType.PASSWORD)
                .build());
        String action = auditLogger.getPasswordUpdateAuditMessageAction();
        assertEquals(action, expectedAction);
    }

    @Test()
    public void testGetPasswordUpdateAuditMessageActionNull() {

        configureCarbonHome();
        String action = auditLogger.getPasswordUpdateAuditMessageAction();
        assertNull(action);
    }

    @Test(description = "Verify both deleted and added users are logged when updating users of a role")
    public void testDoPostUpdateUserListOfRoleWithAddedAndDeletedUsers() {

        String[] deletedUsers = {"removedUser1"};
        String[] newUsers = {"addedUser1"};
        JSONObject dataJson = invokeUpdateUserListOfRole(deletedUsers, newUsers, false);
        String logMsg = logOutput.toString(StandardCharsets.UTF_8);

        assertUserArray(dataJson, ListenerUtils.DELETED_USERS, deletedUsers, false, logMsg);
        assertUserArray(dataJson, ListenerUtils.NEW_USERS, newUsers, false, logMsg);
    }

    @DataProvider(name = "updateUserListOfRoleData")
    public Object[][] updateUserListOfRoleData() {

        return new Object[][]{
                {new String[]{"removedUser1", "removedUser2"}, new String[]{"addedUser1", "addedUser2"}, true},
                {null, new String[]{"addedUser1"}, false},
                {null, new String[]{"addedUser1"}, true},
                {new String[]{"removedUser1"}, null, false},
                {new String[]{"removedUser1"}, null, true},
                {null, null, false},
                {new String[0], new String[0], false}
        };
    }

    @Test(dataProvider = "updateUserListOfRoleData",
            description = "Verify add-only, remove-only, combined, masking, and empty inputs")
    public void testDoPostUpdateUserListOfRoleVariants(String[] deletedUsers, String[] newUsers,
                                                       boolean maskingEnabled) {

        JSONObject dataJson = invokeUpdateUserListOfRole(deletedUsers, newUsers, maskingEnabled);
        String logMsg = logOutput.toString(StandardCharsets.UTF_8);

        assertUserArray(dataJson, ListenerUtils.DELETED_USERS, deletedUsers, maskingEnabled, logMsg);
        assertUserArray(dataJson, ListenerUtils.NEW_USERS, newUsers, maskingEnabled, logMsg);
    }

    private JSONObject invokeUpdateUserListOfRole(String[] deletedUsers, String[] newUsers, boolean maskingEnabled) {

        UserManagementAuditLogger spyLogger = spy(UserManagementAuditLogger.class);
        when(spyLogger.isEnable()).thenReturn(true);

        RealmConfiguration realmConfiguration = mock(RealmConfiguration.class);
        when(realmConfiguration.getUserStoreProperty(UserCoreConstants.RealmConfig.PROPERTY_DOMAIN_NAME))
                .thenReturn("SECONDARY");
        AbstractUserStoreManager userStoreManager = mock(AbstractUserStoreManager.class);
        when(userStoreManager.getRealmConfiguration()).thenReturn(realmConfiguration);

        boolean originalMasking = LoggerUtils.isLogMaskingEnable;
        LoggerUtils.isLogMaskingEnable = maskingEnabled;
        try (MockedStatic<ListenerUtils> listenerUtils = mockStatic(ListenerUtils.class, CALLS_REAL_METHODS)) {
            listenerUtils.when(ListenerUtils::getInitiator).thenReturn("initiator");
            spyLogger.doPostUpdateUserListOfRole("test_role", deletedUsers, newUsers, userStoreManager);
        } finally {
            LoggerUtils.isLogMaskingEnable = originalMasking;
        }

        String logMsg = logOutput.toString(StandardCharsets.UTF_8);
        assertTrue(logMsg.contains("Action=" + ListenerUtils.UPDATE_USERS_OF_ROLE_ACTION),
                "Expected action missing in audit log: " + logMsg);
        assertTrue(logMsg.contains("Target=SECONDARY/test_role"),
                "Expected target missing in audit log: " + logMsg);
        assertTrue(logMsg.contains("Outcome=Success"),
                "Expected outcome missing in audit log: " + logMsg);

        Matcher matcher = DATA_JSON_PATTERN.matcher(logMsg);
        assertTrue(matcher.find(), "Expected Data JSON missing in audit log: " + logMsg);
        JSONObject dataJson = new JSONObject(matcher.group(1));
        int expectedKeyCount = ((deletedUsers != null && deletedUsers.length > 0) ? 1 : 0)
                + ((newUsers != null && newUsers.length > 0) ? 1 : 0);
        assertEquals(dataJson.length(), expectedKeyCount, "Unexpected JSON key count in: " + dataJson);
        return dataJson;
    }

    private void assertUserArray(JSONObject dataJson, String key, String[] expectedUsers,
                                 boolean maskingEnabled, String rawLog) {

        if (expectedUsers == null || expectedUsers.length == 0) {
            assertFalse(dataJson.has(key), "Unexpected key " + key + " in audit Data JSON: " + dataJson);
            return;
        }
        assertTrue(dataJson.has(key), "Missing key " + key + " in audit Data JSON: " + dataJson);
        JSONArray actual = dataJson.getJSONArray(key);
        assertEquals(actual.length(), expectedUsers.length, "Unexpected array length for " + key);
        for (int i = 0; i < expectedUsers.length; i++) {
            String expected = maskingEnabled ? LoggerUtils.getMaskedContent(expectedUsers[i]) : expectedUsers[i];
            assertEquals(actual.getString(i), expected);
            if (maskingEnabled) {
                assertFalse(rawLog.contains(expectedUsers[i]),
                        "Unmasked username leaked in audit log: " + rawLog);
            }
        }
    }

    /**
     * Configures the carbon home system property for the test environment.
     */
    private void configureCarbonHome() {
        String carbonHome = IdentityEventConfigBuilder.class.getResource("/").getFile();
        System.setProperty("carbon.home", carbonHome);
    }
}

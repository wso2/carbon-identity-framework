/*
 * Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com).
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

package org.wso2.carbon.identity.workflow.mgt.listener;

import org.mockito.MockedStatic;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.central.log.mgt.utils.LoggerUtils;
import org.wso2.carbon.identity.core.model.IdentityEventListenerConfig;
import org.wso2.carbon.identity.core.util.IdentityUtil;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Tests that the legacy (V1) workflow audit loggers are disabled when V2 audit logs are enabled.
 */
public class WorkflowAuditLoggerEnablementTest {

    private String originalV2AuditLogsValue;

    @BeforeMethod
    public void setUp() {

        originalV2AuditLogsValue = System.getProperty(LoggerUtils.ENABLE_V2_AUDIT_LOGS);
    }

    @AfterMethod
    public void tearDown() {

        if (originalV2AuditLogsValue == null) {
            System.clearProperty(LoggerUtils.ENABLE_V2_AUDIT_LOGS);
        } else {
            System.setProperty(LoggerUtils.ENABLE_V2_AUDIT_LOGS, originalV2AuditLogsValue);
        }
    }

    @DataProvider(name = "isEnableData")
    public Object[][] isEnableData() {

        return new Object[][]{
                // Listener enabled in config, V2 audit logs enabled, expected isEnable.
                {"true", false, true},
                {"true", true, false},
                {"false", false, false},
                {"false", true, false}
        };
    }

    @Test(dataProvider = "isEnableData")
    public void testWorkflowAuditLoggerIsEnable(String listenerEnabled, boolean v2AuditLogsEnabled,
                                                boolean expected) {

        try (MockedStatic<IdentityUtil> identityUtil = mockListenerConfig(listenerEnabled)) {
            System.setProperty(LoggerUtils.ENABLE_V2_AUDIT_LOGS, String.valueOf(v2AuditLogsEnabled));
            Assert.assertEquals(new WorkflowAuditLogger().isEnable(), expected);
        }
    }

    @Test(dataProvider = "isEnableData")
    public void testWorkflowExecutorAuditLoggerIsEnable(String listenerEnabled, boolean v2AuditLogsEnabled,
                                                        boolean expected) {

        try (MockedStatic<IdentityUtil> identityUtil = mockListenerConfig(listenerEnabled)) {
            System.setProperty(LoggerUtils.ENABLE_V2_AUDIT_LOGS, String.valueOf(v2AuditLogsEnabled));
            Assert.assertEquals(new WorkflowExecutorAuditLogger().isEnable(), expected);
        }
    }

    private MockedStatic<IdentityUtil> mockListenerConfig(String listenerEnabled) {

        IdentityEventListenerConfig listenerConfig = mock(IdentityEventListenerConfig.class);
        when(listenerConfig.getEnable()).thenReturn(listenerEnabled);
        MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
        identityUtil.when(() -> IdentityUtil.readEventListenerProperty(anyString(), anyString()))
                .thenReturn(listenerConfig);
        return identityUtil;
    }
}

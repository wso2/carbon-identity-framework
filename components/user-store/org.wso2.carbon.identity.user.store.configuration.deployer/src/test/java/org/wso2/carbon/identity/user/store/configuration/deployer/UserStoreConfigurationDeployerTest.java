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

package org.wso2.carbon.identity.user.store.configuration.deployer;

import org.apache.axis2.deployment.repository.util.DeploymentFileData;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.base.api.ServerConfigurationService;
import org.wso2.carbon.identity.core.util.IdentityUtil;
import org.wso2.carbon.identity.user.store.configuration.deployer.internal.UserStoreConfigComponent;
import org.wso2.carbon.user.api.Properties;
import org.wso2.carbon.user.api.Property;
import org.wso2.carbon.user.core.common.UserStoreDeploymentManager;
import org.wso2.carbon.user.core.tracker.UserStoreManagerRegistry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;

/**
 * Unit tests for {@link UserStoreConfigurationDeployer}.
 */
public class UserStoreConfigurationDeployerTest {

    private static final String USERSTORE_FILE_NAME = "SECONDARY.xml";
    private static final String ENCRYPTED_USERSTORE_FILE_NAME = "SECONDARY.enc";
    private static final String AGENT_USERSTORE_MANAGER_CLASS =
            "org.wso2.carbon.identity.agent.manager.AgentUserStoreManager";
    private static final String CUSTOM_USERSTORE_MANAGER_CLASS = "com.example.CustomUserStoreManager";
    private static final String JDBC_USERSTORE_MANAGER_CLASS =
            "org.wso2.carbon.user.core.jdbc.UniqueIDJDBCUserStoreManager";

    private Path userStoreDirectory;

    @BeforeMethod
    public void setUp() throws IOException {

        userStoreDirectory = Files.createTempDirectory("userstores");
    }

    @AfterMethod
    public void tearDown() throws IOException {

        try (Stream<Path> paths = Files.walk(userStoreDirectory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        }
    }

    @DataProvider(name = "userStoreDeploymentDataProvider")
    public Object[][] userStoreDeploymentDataProvider() {

        return new Object[][]{
                // The user store manager class is registered: deployed as before.
                {userStoreConfiguration(JDBC_USERSTORE_MANAGER_CLASS), new String[]{JDBC_USERSTORE_MANAGER_CLASS},
                        true},
                // Agent identity enabled, so the agent user store manager is registered: deployed as before.
                {userStoreConfiguration(AGENT_USERSTORE_MANAGER_CLASS),
                        new String[]{JDBC_USERSTORE_MANAGER_CLASS, AGENT_USERSTORE_MANAGER_CLASS}, true},
                // Agent identity disabled, so the agent user store manager is not registered: skipped.
                {userStoreConfiguration(AGENT_USERSTORE_MANAGER_CLASS), new String[]{JDBC_USERSTORE_MANAGER_CLASS},
                        false},
                // A custom user store manager whose bundle is not available: skipped.
                {userStoreConfiguration(CUSTOM_USERSTORE_MANAGER_CLASS), new String[]{JDBC_USERSTORE_MANAGER_CLASS},
                        false},
                // The class is matched exactly as the kernel does, so surrounding spaces do not match: skipped.
                {userStoreConfiguration(" " + JDBC_USERSTORE_MANAGER_CLASS + " "),
                        new String[]{JDBC_USERSTORE_MANAGER_CLASS}, false},
                // The file does not define a user store manager class: skipped.
                {"<UserStoreManager><Property name=\"DomainName\">SECONDARY</Property></UserStoreManager>",
                        new String[]{JDBC_USERSTORE_MANAGER_CLASS}, false},
                // The file cannot be parsed: deployed as before, so the kernel reports the error.
                {"<UserStoreManager class=", new String[]{JDBC_USERSTORE_MANAGER_CLASS}, true},
                // An external DTD must not be loaded while reading the user store manager class. If it was, the
                // missing DTD would fail the read and the file would be deployed instead of being skipped.
                {"<!DOCTYPE UserStoreManager SYSTEM \"file:///non-existent/userstore.dtd\">"
                        + userStoreConfiguration(CUSTOM_USERSTORE_MANAGER_CLASS),
                        new String[]{JDBC_USERSTORE_MANAGER_CLASS}, false}
        };
    }

    @Test(dataProvider = "userStoreDeploymentDataProvider")
    public void testDeployUserStoreConfiguration(String userStoreConfiguration, String[] registeredClasses,
                                                boolean isDeploymentExpected) throws Exception {

        Path userStoreFile = Files.write(userStoreDirectory.resolve(USERSTORE_FILE_NAME),
                userStoreConfiguration.getBytes(StandardCharsets.UTF_8));
        DeploymentFileData deploymentFileData = mock(DeploymentFileData.class);
        when(deploymentFileData.getName()).thenReturn(USERSTORE_FILE_NAME);
        when(deploymentFileData.getAbsolutePath()).thenReturn(userStoreFile.toString());
        List<String> registeredClassList = Arrays.asList(registeredClasses);

        try (MockedStatic<UserStoreConfigComponent> userStoreConfigComponent =
                     mockStatic(UserStoreConfigComponent.class);
             MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<UserStoreManagerRegistry> userStoreManagerRegistry =
                     mockStatic(UserStoreManagerRegistry.class);
             MockedConstruction<UserStoreDeploymentManager> userStoreDeploymentManagers =
                     mockConstruction(UserStoreDeploymentManager.class)) {

            mockDeploymentEnvironment(userStoreConfigComponent, identityUtil, userStoreManagerRegistry,
                    registeredClassList);

            new UserStoreConfigurationDeployer().deploy(deploymentFileData);

            assertEquals(userStoreDeploymentManagers.constructed().size(), isDeploymentExpected ? 1 : 0);
            if (isDeploymentExpected) {
                verify(userStoreDeploymentManagers.constructed().get(0)).deploy(userStoreFile.toString());
            }
        }
    }

    @DataProvider(name = "encryptedUserStoreDeploymentDataProvider")
    public Object[][] encryptedUserStoreDeploymentDataProvider() {

        return new Object[][]{
                // The user store manager class is registered: the .enc file is converted to an .xml file as before.
                {userStoreConfiguration(JDBC_USERSTORE_MANAGER_CLASS), true},
                // The user store manager class is not registered: skipped, and the .enc file is left as it is.
                {userStoreConfiguration(CUSTOM_USERSTORE_MANAGER_CLASS), false},
                // The file does not define a user store manager class: skipped, and the .enc file is left as it is.
                {"<UserStoreManager><Property name=\"DomainName\">SECONDARY</Property></UserStoreManager>", false}
        };
    }

    @Test(dataProvider = "encryptedUserStoreDeploymentDataProvider")
    public void testDeployEncryptedUserStoreConfiguration(String userStoreConfiguration, boolean isConversionExpected)
            throws Exception {

        Path encryptedUserStoreFile = Files.write(userStoreDirectory.resolve(ENCRYPTED_USERSTORE_FILE_NAME),
                userStoreConfiguration.getBytes(StandardCharsets.UTF_8));
        Path userStoreFile = userStoreDirectory.resolve(USERSTORE_FILE_NAME);
        DeploymentFileData deploymentFileData = mock(DeploymentFileData.class);
        when(deploymentFileData.getName()).thenReturn(ENCRYPTED_USERSTORE_FILE_NAME);
        when(deploymentFileData.getAbsolutePath()).thenReturn(encryptedUserStoreFile.toString());

        try (MockedStatic<UserStoreConfigComponent> userStoreConfigComponent =
                     mockStatic(UserStoreConfigComponent.class);
             MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class);
             MockedStatic<UserStoreManagerRegistry> userStoreManagerRegistry =
                     mockStatic(UserStoreManagerRegistry.class);
             MockedConstruction<UserStoreDeploymentManager> userStoreDeploymentManagers =
                     mockConstruction(UserStoreDeploymentManager.class)) {

            mockDeploymentEnvironment(userStoreConfigComponent, identityUtil, userStoreManagerRegistry,
                    Arrays.asList(JDBC_USERSTORE_MANAGER_CLASS));

            new UserStoreConfigurationDeployer().deploy(deploymentFileData);

            // The .enc file is only converted here. The converted .xml file is deployed in a separate deployment.
            assertEquals(userStoreDeploymentManagers.constructed().size(), 0);
            assertEquals(Files.exists(userStoreFile), isConversionExpected);
            assertEquals(Files.exists(encryptedUserStoreFile), !isConversionExpected);
        }
    }

    private static void mockDeploymentEnvironment(MockedStatic<UserStoreConfigComponent> userStoreConfigComponent,
                                                  MockedStatic<IdentityUtil> identityUtil,
                                                  MockedStatic<UserStoreManagerRegistry> userStoreManagerRegistry,
                                                  List<String> registeredClasses) {

        userStoreConfigComponent.when(UserStoreConfigComponent::getServerConfigurationService)
                .thenReturn(mock(ServerConfigurationService.class));
        identityUtil.when(IdentityUtil::getSecuredDocumentBuilderFactory).thenCallRealMethod();
        userStoreManagerRegistry.when(() -> UserStoreManagerRegistry.getUserStoreProperties(any()))
                .thenAnswer(invocation -> {
                    if (!registeredClasses.contains(invocation.<String>getArgument(0))) {
                        return null;
                    }
                    Properties properties = new Properties();
                    properties.setMandatoryProperties(new Property[0]);
                    return properties;
                });
    }

    private static String userStoreConfiguration(String userStoreManagerClass) {

        return "<UserStoreManager class=\"" + userStoreManagerClass + "\">"
                + "<Property name=\"DomainName\">SECONDARY</Property>"
                + "</UserStoreManager>";
    }
}

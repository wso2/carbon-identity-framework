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

package org.wso2.carbon.identity.central.log.mgt.utils;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.testng.Assert.assertEquals;

/**
 * Unit tests for {@link LoggerUtils}.
 */
public class LoggerUtilsTest {

    private static final String ACTION_ENDPOINT = LogConstants.TenantOwnedFailure.ACTION_ENDPOINT;

    @DataProvider
    public Object[][] categoryListedTestData() {

        return new Object[][]{
                // Config value, category, expected.
                {null, ACTION_ENDPOINT, false},
                {ACTION_ENDPOINT, ACTION_ENDPOINT, true},
                {" " + ACTION_ENDPOINT + " ", ACTION_ENDPOINT, true},
                {"email_provider", ACTION_ENDPOINT, false},
                {Arrays.asList("email_provider", ACTION_ENDPOINT), ACTION_ENDPOINT, true},
                {Arrays.asList("email_provider", "sms_provider"), ACTION_ENDPOINT, false},
                {Collections.emptyList(), ACTION_ENDPOINT, false},
                {Arrays.asList(ACTION_ENDPOINT), null, false},
                {Arrays.asList(ACTION_ENDPOINT), " ", false},
        };
    }

    @Test(dataProvider = "categoryListedTestData")
    public void testIsCategoryListed(Object configValue, String category, boolean expected) {

        assertEquals(LoggerUtils.isCategoryListed(configValue, category), expected);
    }
}

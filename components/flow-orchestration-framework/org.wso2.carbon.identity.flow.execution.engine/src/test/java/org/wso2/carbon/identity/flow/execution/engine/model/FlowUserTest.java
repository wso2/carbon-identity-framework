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

package org.wso2.carbon.identity.flow.execution.engine.model;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.application.authentication.framework.util.FrameworkConstants;

import java.util.HashMap;
import java.util.Map;

/**
 * Unit tests for {@link FlowUser}.
 */
public class FlowUserTest {

    private static final String MAX_ATTEMPTS_EXCEEDED = "MAX_ATTEMPTS_EXCEEDED";
    private static final long ONE_MINUTE = 60000L;
    private static final long TEN_MINUTES = 600000L;

    @DataProvider(name = "accountLockData")
    public Object[][] accountLockData() {

        return new Object[][]{
                // accountLocked, lockedReason, unlockTime, expected isAccountLocked
                {null, null, null, false},
                {"false", null, null, false},
                {"false", MAX_ATTEMPTS_EXCEEDED, unlockTimeFromNow(-ONE_MINUTE), false},
                {"true", MAX_ATTEMPTS_EXCEEDED, unlockTimeFromNow(-ONE_MINUTE), false},
                {"true", MAX_ATTEMPTS_EXCEEDED, unlockTimeFromNow(TEN_MINUTES), true},
                {"true", MAX_ATTEMPTS_EXCEEDED, "0", true},
                {"true", MAX_ATTEMPTS_EXCEEDED, "invalid", true},
                {"true", MAX_ATTEMPTS_EXCEEDED, "", true},
                {"true", MAX_ATTEMPTS_EXCEEDED, null, true},
                {"true", "ADMIN_INITIATED", unlockTimeFromNow(-ONE_MINUTE), true},
                {"true", "PENDING_ADMIN_FORCED_USER_PASSWORD_RESET", unlockTimeFromNow(-ONE_MINUTE), true},
                {"true", "PENDING_EMAIL_VERIFICATION", unlockTimeFromNow(-ONE_MINUTE), true},
                {"true", null, unlockTimeFromNow(-ONE_MINUTE), true},
                {"true", "", unlockTimeFromNow(-ONE_MINUTE), true}
        };
    }

    @Test(dataProvider = "accountLockData")
    public void testIsAccountLocked(String accountLocked, String lockedReason, String unlockTime,
                                    boolean expected) {

        FlowUser flowUser = new FlowUser();
        Map<String, String> claims = new HashMap<>();
        putIfNotNull(claims, FrameworkConstants.ACCOUNT_LOCKED_CLAIM_URI, accountLocked);
        putIfNotNull(claims, FrameworkConstants.ACCOUNT_LOCKED_REASON_CLAIM_URI, lockedReason);
        putIfNotNull(claims, FrameworkConstants.ACCOUNT_UNLOCK_TIME_CLAIM, unlockTime);
        flowUser.addClaims(claims);

        Assert.assertEquals(flowUser.isAccountLocked(), expected);
    }

    private static String unlockTimeFromNow(long offsetMillis) {

        return String.valueOf(System.currentTimeMillis() + offsetMillis);
    }

    private static void putIfNotNull(Map<String, String> claims, String claimUri, String value) {

        if (value != null) {
            claims.put(claimUri, value);
        }
    }
}

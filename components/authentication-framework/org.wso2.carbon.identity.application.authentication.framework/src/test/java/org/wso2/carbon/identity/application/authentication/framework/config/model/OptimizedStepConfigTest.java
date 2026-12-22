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
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.application.authentication.framework.config.model;

import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Unit tests for OptimizedStepConfig.
 */
public class OptimizedStepConfigTest {

    private StepConfig roundTrip(StepConfig stepConfig) throws Exception {

        return new OptimizedStepConfig(stepConfig).getStepConfig();
    }

    @Test
    public void testAllAuthenticationOptionsSelectableIsKept() throws Exception {

        StepConfig stepConfig = new StepConfig();
        stepConfig.setOrder(2);
        stepConfig.setAllAuthenticationOptionsSelectable(true);

        Assert.assertTrue(roundTrip(stepConfig).isAllAuthenticationOptionsSelectable(),
                "A step that keeps all its authentication options selectable should stay that way once the " +
                        "session context is loaded back.");
    }

    @Test
    public void testAllAuthenticationOptionsSelectableIsUnsetByDefault() throws Exception {

        StepConfig stepConfig = new StepConfig();
        stepConfig.setOrder(2);

        Assert.assertFalse(roundTrip(stepConfig).isAllAuthenticationOptionsSelectable(),
                "A step no authentication script asked for should not keep its options selectable.");
    }
}

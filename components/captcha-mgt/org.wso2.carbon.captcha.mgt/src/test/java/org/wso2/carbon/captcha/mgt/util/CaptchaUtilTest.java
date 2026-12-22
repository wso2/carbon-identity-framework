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

package org.wso2.carbon.captcha.mgt.util;

import com.google.code.kaptcha.util.Config;
import org.testng.annotations.Test;

import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Unit tests for the captcha text generation in {@link CaptchaUtil}.
 */
public class CaptchaUtilTest {

    @Test
    public void testGenerateCaptchaTextUsesKaptchaConfiguration() {

        Config config = new Config(new Properties());
        String characters = new String(config.getTextProducerCharString());
        for (int i = 0; i < 200; i++) {
            String text = CaptchaUtil.generateCaptchaText(config.getTextProducerCharString(),
                    config.getTextProducerCharLength());
            assertEquals(text.length(), config.getTextProducerCharLength());
            for (char c : text.toCharArray()) {
                assertTrue(characters.indexOf(c) >= 0, "Unexpected character: " + c);
            }
        }
    }

    @Test
    public void testGenerateCaptchaTextIsNotRepeated() {

        Set<String> texts = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            texts.add(CaptchaUtil.generateCaptchaText("abcde2345678gfynmnpwx".toCharArray(), 5));
        }
        assertTrue(texts.size() > 90, "Generated captcha texts repeat too often: " + texts.size());
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void testGenerateCaptchaTextWithEmptyCharacters() {

        CaptchaUtil.generateCaptchaText(new char[0], 5);
    }

    @Test(expectedExceptions = IllegalArgumentException.class)
    public void testGenerateCaptchaTextWithInvalidLength() {

        CaptchaUtil.generateCaptchaText("abc".toCharArray(), 0);
    }
}

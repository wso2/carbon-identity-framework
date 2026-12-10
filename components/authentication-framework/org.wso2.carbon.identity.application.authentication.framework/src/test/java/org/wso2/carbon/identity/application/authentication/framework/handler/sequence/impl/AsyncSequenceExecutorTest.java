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

package org.wso2.carbon.identity.application.authentication.framework.handler.sequence.impl;

import org.mockito.MockedStatic;
import org.slf4j.MDC;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.application.authentication.framework.AsyncCaller;
import org.wso2.carbon.identity.application.authentication.framework.AsyncReturn;
import org.wso2.carbon.identity.application.authentication.framework.context.AuthenticationContext;
import org.wso2.carbon.identity.application.authentication.framework.exception.FrameworkException;
import org.wso2.carbon.identity.application.authentication.framework.internal.FrameworkServiceDataHolder;
import org.wso2.carbon.identity.application.authentication.framework.model.LongWaitStatus;
import org.wso2.carbon.identity.application.authentication.framework.store.LongWaitStatusStoreService;
import org.wso2.carbon.identity.common.testng.WithCarbonHome;
import org.wso2.carbon.identity.core.util.IdentityUtil;

import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link AsyncSequenceExecutor}.
 * <p>
 * An async process may call back on a thread it owns, such as an HTTP client I/O thread, which keeps the logging
 * context of whichever request created it. These tests simulate such a thread and check the logging context the
 * return function runs with.
 */
@WithCarbonHome
public class AsyncSequenceExecutorTest {

    private static final String CORRELATION_ID = "Correlation-ID";

    private AsyncSequenceExecutor asyncSequenceExecutor;
    private ExecutorService callbackThread;
    private LongWaitStatusStoreService previousLongWaitStatusStoreService;

    @BeforeClass
    public void setUp() throws Exception {

        try (MockedStatic<IdentityUtil> identityUtil = mockStatic(IdentityUtil.class)) {
            identityUtil.when(() -> IdentityUtil.getProperty(anyString())).thenReturn(null);
            asyncSequenceExecutor = new AsyncSequenceExecutor();
            asyncSequenceExecutor.init();
        }

        LongWaitStatusStoreService longWaitStatusStoreService = mock(LongWaitStatusStoreService.class);
        when(longWaitStatusStoreService.getWait(anyString())).thenReturn(new LongWaitStatus());
        previousLongWaitStatusStoreService = FrameworkServiceDataHolder.getInstance().getLongWaitStatusStoreService();
        FrameworkServiceDataHolder.getInstance().setLongWaitStatusStoreService(longWaitStatusStoreService);

        // A long-lived callback thread that still carries the logging context of an earlier request.
        callbackThread = Executors.newSingleThreadExecutor();
        callbackThread.submit(() -> {
            MDC.clear();
            MDC.put(CORRELATION_ID, "earlier-request");
        }).get();
    }

    @AfterClass
    public void tearDown() {

        callbackThread.shutdownNow();
        FrameworkServiceDataHolder.getInstance().setLongWaitStatusStoreService(previousLongWaitStatusStoreService);
    }

    @AfterMethod
    public void clearLoggingContext() {

        MDC.clear();
    }

    @Test
    public void testCallbackThreadCarriesEarlierRequestContext() throws Exception {

        // Control: proves the simulated callback thread really holds a stale context.
        Assert.assertEquals(callbackThread.submit(() -> MDC.get(CORRELATION_ID)).get(), "earlier-request");
    }

    @Test
    public void testReturnFunctionRunsWithRequestLoggingContext() throws Exception {

        MDC.put(CORRELATION_ID, "current-request");
        Assert.assertEquals(runAsyncProcessAndCaptureReturnCorrelationId(), "current-request");
    }

    @Test
    public void testReturnFunctionDoesNotInheritCallbackThreadContext() throws Exception {

        MDC.clear();
        Assert.assertNull(runAsyncProcessAndCaptureReturnCorrelationId());
    }

    /**
     * Runs an async process that calls back on the simulated callback thread and returns the correlation id the
     * return function observed.
     */
    private String runAsyncProcessAndCaptureReturnCorrelationId() throws Exception {

        AtomicReference<String> seenCorrelationId = new AtomicReference<>();
        CountDownLatch returned = new CountDownLatch(1);

        AsyncCaller caller = (context, asyncReturn) -> callbackThread.execute(() -> {
            try {
                asyncReturn.accept(context, Collections.emptyMap(), "success");
            } catch (FrameworkException e) {
                throw new IllegalStateException(e);
            }
        });
        AsyncReturn returnFunction = (context, data, result) -> {
            seenCorrelationId.set(MDC.get(CORRELATION_ID));
            returned.countDown();
        };

        AuthenticationContext authenticationContext = new AuthenticationContext();
        authenticationContext.setContextIdentifier("context-id");
        asyncSequenceExecutor.exec(caller, returnFunction, authenticationContext);

        Assert.assertTrue(returned.await(10, TimeUnit.SECONDS), "The return function was not called.");
        return seenCorrelationId.get();
    }
}

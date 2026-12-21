/*
 * Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.configuration.mgt.core.dao.impl;

import org.mockito.MockedStatic;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.configuration.mgt.core.cache.ResourceByIdCache;
import org.wso2.carbon.identity.configuration.mgt.core.cache.ResourceByIdCacheKey;
import org.wso2.carbon.identity.configuration.mgt.core.cache.ResourceByNameCache;
import org.wso2.carbon.identity.configuration.mgt.core.cache.ResourceByNameCacheKey;
import org.wso2.carbon.identity.configuration.mgt.core.cache.ResourceCacheEntry;
import org.wso2.carbon.identity.configuration.mgt.core.dao.ConfigurationDAO;
import org.wso2.carbon.identity.configuration.mgt.core.internal.ConfigurationManagerComponentDataHolder;
import org.wso2.carbon.identity.configuration.mgt.core.model.Resource;
import org.wso2.carbon.user.core.service.RealmService;
import org.wso2.carbon.user.core.tenant.TenantManager;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertSame;

/**
 * Unit tests for {@link CachedBackedConfigurationDAO}.
 */
public class CachedBackedConfigurationDAOTest {

    private static final int TENANT_ID = -1234;
    private static final String TENANT_DOMAIN = "carbon.super";
    private static final String RESOURCE_TYPE_ID = "test-resource-type-id";
    private static final String RESOURCE_TYPE_NAME = "test-resource-type";
    private static final String RESOURCE_NAME = "test-resource";
    private static final String RESOURCE_ID = "test-resource-id";

    private ConfigurationDAO configurationDAO;
    private ResourceByIdCache resourceByIdCache;
    private ResourceByNameCache resourceByNameCache;
    private MockedStatic<ResourceByIdCache> resourceByIdCacheMockedStatic;
    private MockedStatic<ResourceByNameCache> resourceByNameCacheMockedStatic;
    private Resource resource;

    @BeforeMethod
    public void setUp() throws Exception {

        configurationDAO = mock(ConfigurationDAO.class);
        resourceByIdCache = mock(ResourceByIdCache.class);
        resourceByNameCache = mock(ResourceByNameCache.class);
        resourceByIdCacheMockedStatic = mockStatic(ResourceByIdCache.class);
        resourceByNameCacheMockedStatic = mockStatic(ResourceByNameCache.class);
        resourceByIdCacheMockedStatic.when(ResourceByIdCache::getInstance).thenReturn(resourceByIdCache);
        resourceByNameCacheMockedStatic.when(ResourceByNameCache::getInstance).thenReturn(resourceByNameCache);

        RealmService realmService = mock(RealmService.class);
        TenantManager tenantManager = mock(TenantManager.class);
        when(realmService.getTenantManager()).thenReturn(tenantManager);
        when(tenantManager.getDomain(TENANT_ID)).thenReturn(TENANT_DOMAIN);
        ConfigurationManagerComponentDataHolder.getInstance().setRealmService(realmService);

        resource = new Resource(RESOURCE_NAME, RESOURCE_TYPE_NAME);
        resource.setResourceId(RESOURCE_ID);
        resource.setTenantDomain(TENANT_DOMAIN);
        when(configurationDAO.getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME)).thenReturn(resource);
    }

    @AfterMethod
    public void tearDown() {

        ConfigurationManagerComponentDataHolder.getInstance().setIdentityCoreInitialized(false);
        ConfigurationManagerComponentDataHolder.getInstance().setRealmService(null);
        resourceByIdCacheMockedStatic.close();
        resourceByNameCacheMockedStatic.close();
    }

    @Test(description = "The caches must not be created when the DAO is created, even if identity core is ready.")
    public void testCachesAreNotCreatedInConstructor() {

        ConfigurationManagerComponentDataHolder.getInstance().setIdentityCoreInitialized(true);
        new CachedBackedConfigurationDAO(configurationDAO);

        resourceByIdCacheMockedStatic.verify(ResourceByIdCache::getInstance, never());
        resourceByNameCacheMockedStatic.verify(ResourceByNameCache::getInstance, never());
    }

    @Test(description = "Until identity core is initialized, reads and writes must go to the DAO without the caches.")
    public void testCachesAreBypassedUntilIdentityCoreIsInitialized() throws Exception {

        ConfigurationManagerComponentDataHolder.getInstance().setIdentityCoreInitialized(false);
        CachedBackedConfigurationDAO cachedBackedConfigurationDAO = new CachedBackedConfigurationDAO(configurationDAO);

        assertSame(cachedBackedConfigurationDAO.getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME), resource);
        assertSame(cachedBackedConfigurationDAO.getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME), resource);
        cachedBackedConfigurationDAO.addResource(resource);
        cachedBackedConfigurationDAO.replaceResource(resource);
        cachedBackedConfigurationDAO.deleteResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);

        verify(configurationDAO, times(2)).getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);
        verify(configurationDAO).addResource(resource);
        verify(configurationDAO).replaceResource(resource);
        verify(configurationDAO).deleteResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);
        resourceByIdCacheMockedStatic.verify(ResourceByIdCache::getInstance, never());
        resourceByNameCacheMockedStatic.verify(ResourceByNameCache::getInstance, never());
    }

    @Test(description = "Once identity core is initialized, a cache miss must populate both caches.")
    public void testCacheMissPopulatesCachesOnceIdentityCoreIsInitialized() throws Exception {

        CachedBackedConfigurationDAO cachedBackedConfigurationDAO = new CachedBackedConfigurationDAO(configurationDAO);
        ConfigurationManagerComponentDataHolder.getInstance().setIdentityCoreInitialized(true);

        assertSame(cachedBackedConfigurationDAO.getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME), resource);

        verify(resourceByNameCache).getValueFromCache(any(ResourceByNameCacheKey.class));
        verify(configurationDAO).getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);
        verify(resourceByIdCache).addToCacheOnRead(any(ResourceByIdCacheKey.class), any(ResourceCacheEntry.class));
        verify(resourceByNameCache).addToCacheOnRead(any(ResourceByNameCacheKey.class), any(ResourceCacheEntry.class));
    }

    @Test(description = "Once identity core is initialized, a cache hit must be served without calling the DAO.")
    public void testCacheHitIsServedOnceIdentityCoreIsInitialized() throws Exception {

        CachedBackedConfigurationDAO cachedBackedConfigurationDAO = new CachedBackedConfigurationDAO(configurationDAO);
        ConfigurationManagerComponentDataHolder.getInstance().setIdentityCoreInitialized(true);
        when(resourceByNameCache.getValueFromCache(any(ResourceByNameCacheKey.class)))
                .thenReturn(new ResourceCacheEntry(resource));

        assertSame(cachedBackedConfigurationDAO.getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME), resource);

        verify(configurationDAO, never()).getResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);
    }

    @Test(description = "Once identity core is initialized, deleting a cached resource must clear both caches.")
    public void testDeleteClearsCachesOnceIdentityCoreIsInitialized() throws Exception {

        CachedBackedConfigurationDAO cachedBackedConfigurationDAO = new CachedBackedConfigurationDAO(configurationDAO);
        ConfigurationManagerComponentDataHolder.getInstance().setIdentityCoreInitialized(true);
        when(resourceByNameCache.getValueFromCache(any(ResourceByNameCacheKey.class)))
                .thenReturn(new ResourceCacheEntry(resource));

        cachedBackedConfigurationDAO.deleteResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);

        verify(configurationDAO).deleteResourceByName(TENANT_ID, RESOURCE_TYPE_ID, RESOURCE_NAME);
        verify(resourceByIdCache).clearCacheEntry(any(ResourceByIdCacheKey.class));
        verify(resourceByNameCache).clearCacheEntry(any(ResourceByNameCacheKey.class));
    }
}

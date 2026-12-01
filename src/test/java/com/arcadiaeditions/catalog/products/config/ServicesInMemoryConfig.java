package com.arcadiaeditions.catalog.products.config;

import com.arcadiaeditions.catalog.products.*;
import com.arcadiaeditions.catalog.products.domain.*;
import com.arcadiaeditions.catalog.products.events.*;
import com.arcadiaeditions.catalog.products.mappers.*;
import com.arcadiaeditions.config.TestDataLoader;
import java.time.Clock;
import java.util.List;
import org.mapstruct.factory.Mappers;

/**
 * In-memory services. Constructed the same way the CDI beans are, without a container.
 */
public class ServicesInMemoryConfig extends RepositoriesInMemoryConfig {

    private final Clock clock = com.arcadiaeditions.common.TestClock.fixed();

    public Clock clock() {
        return clock;
    }

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    protected final ProductCatalogService productCatalogService = new ProductCatalogServiceImpl(
            productRepository(),
            Mappers.getMapper(ProductCatalogServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class));

    public ProductCatalogService productCatalogService() {
        return productCatalogService;
    }

    static List<Product> _products;

    public void reloadTestData() {

        var testDataLoader = new TestDataLoader(List.of(Product.class));
        var products = _products != null ? _products : testDataLoader.loadCollectionTestDataAsObjects(Product.class);
        productRepository().deleteAll();
        productRepository().saveAll(products);
        eventPublisher.getEvents().clear();
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}

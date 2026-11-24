package com.arcadiaeditions.catalog.products;

import com.arcadiaeditions.catalog.products.domain.*;
import com.arcadiaeditions.catalog.products.domain.events.*;
import com.arcadiaeditions.catalog.products.dtos.*;
import com.arcadiaeditions.catalog.products.mappers.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service implementation for managing [Product].
 */
@ApplicationScoped
@Transactional
public class ProductCatalogServiceImpl implements ProductCatalogService {

    private final ProductRepository productRepository;

    private final ProductCatalogServiceMapper productCatalogServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public ProductCatalogServiceImpl(
            ProductRepository productRepository,
            ProductCatalogServiceMapper productCatalogServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.productRepository = productRepository;

        this.productCatalogServiceMapper = productCatalogServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public Product createProduct(CreateProductInput input) {

        log.debug("[CRUD] Request to save Product: {}", input);
        var product = productCatalogServiceMapper.update(new Product(), input);
        product = productRepository.save(product);
        // TODO: may need to reload the entity to fetch relationships 'mapped by id'
        return product;
    }

    @Override
    public Product updateProduct(Long id, UpdateProductInput input) {

        log.debug("Request updateProduct: {} {}", id, input);

        var existingProduct = productRepository.findById(id);
        if (existingProduct == null) {
            throw new java.util.NoSuchElementException("Product not found with id: " + id);
        }
        ProductTransitions.ensureCanUpdateProduct(existingProduct);
        productCatalogServiceMapper.update(existingProduct, input);
        existingProduct.setStatus(ProductStatus.DRAFT);
        var saved = productRepository.save(existingProduct);
        return saved;
    }

    @Override
    public Product publishProduct(Long id) {

        log.debug("Request publishProduct: {}", id);

        var existingProduct = productRepository.findById(id);
        if (existingProduct == null) {
            throw new java.util.NoSuchElementException("Product not found with id: " + id);
        }
        ProductTransitions.ensureCanPublishProduct(existingProduct);
        existingProduct.setStatus(ProductStatus.PUBLISHED);
        var product = productRepository.save(existingProduct);
        // emit events
        eventPublisher.onProductPublished(eventsMapper.asProductPublished(product));
        return product;
    }

    @Override
    public Product retireProduct(Long id) {

        log.debug("Request retireProduct: {}", id);

        var existingProduct = productRepository.findById(id);
        if (existingProduct == null) {
            throw new java.util.NoSuchElementException("Product not found with id: " + id);
        }
        ProductTransitions.ensureCanRetireProduct(existingProduct);
        existingProduct.setStatus(ProductStatus.RETIRED);
        var product = productRepository.save(existingProduct);
        // emit events
        eventPublisher.onProductRetired(eventsMapper.asProductRetired(product));
        return product;
    }
}

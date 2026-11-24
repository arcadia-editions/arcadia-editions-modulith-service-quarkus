package com.arcadiaeditions.catalog.products.config;

import com.arcadiaeditions.catalog.products.*;
import com.arcadiaeditions.catalog.products.inmemory.*;

public class RepositoriesInMemoryConfig {

    protected final ProductRepositoryInMemory productRepository = new ProductRepositoryInMemory();

    public ProductRepositoryInMemory productRepository() {
        return productRepository;
    }
}

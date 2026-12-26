package com.sakshi.flashsale.product;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.modelmapper.ModelMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.ReflectionUtils;

import com.sakshi.flashsale.aspect.LogExecutionTime;
import com.sakshi.flashsale.common.PageResponse;
import com.sakshi.flashsale.config.CacheConfig;
import com.sakshi.flashsale.exceptions.BadRequestException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;

@Service
public class ProductService {

    private static final Set<String> NON_UPDATABLE_FIELDS =
            Set.of("id", "createdAt", "updatedAt", "createdBy", "updatedBy");
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "name", "price", "stock", "createdAt");
    private static final int MAX_PAGE_SIZE = 100;

    private final ProductRepository productRepository;
    private final ModelMapper modelMapper;

    public ProductService(ProductRepository productRepository, ModelMapper modelMapper) {
        this.productRepository = productRepository;
        this.modelMapper = modelMapper;
    }

    // Cache-aside: Redis first, DB only on a miss; a missing product is not cached
    @Cacheable(cacheNames = CacheConfig.PRODUCTS, key = "#id", unless = "#result == null")
    public Optional<ProductDTO> getProductById(Long id) {
        return productRepository.findById(id)
                .map(productEntity -> modelMapper.map(productEntity, ProductDTO.class));
    }

    @LogExecutionTime
    public PageResponse<ProductSummary> getAllProducts(int pageNumber, int pageSize, String sortBy, String sortDir) {
        if (!SORTABLE_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Cannot sort by '" + sortBy + "'. Allowed: " + SORTABLE_FIELDS);
        }
        if (pageNumber < 0) {
            throw new BadRequestException("Page number cannot be negative");
        }
        int safePageSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
        Sort.Direction direction = "desc".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;

        Pageable pageable = PageRequest.of(pageNumber, safePageSize, Sort.by(direction, sortBy));
        return PageResponse.from(productRepository.findAllBy(pageable));
    }

    // A new product was never in the cache, so there is nothing to evict
    public ProductDTO createNewProduct(ProductDTO inputProduct) {
        ProductEntity toSaveEntity = modelMapper.map(inputProduct, ProductEntity.class);
        toSaveEntity.setId(null);
        toSaveEntity.setCreatedAt(null);
        toSaveEntity.setUpdatedAt(null);
        ProductEntity savedProductEntity = productRepository.save(toSaveEntity);
        return modelMapper.map(savedProductEntity, ProductDTO.class);
    }

    // Writes evict instead of updating the cache: two parallel updates can't leave the cache out of order
    @CacheEvict(cacheNames = CacheConfig.PRODUCTS, key = "#productId")
    public ProductDTO updateProductById(Long productId, ProductDTO productDTO) {
        ProductEntity existingProduct = getProductEntityOrThrow(productId);
        existingProduct.setName(productDTO.getName());
        existingProduct.setDescription(productDTO.getDescription());
        existingProduct.setPrice(productDTO.getPrice());
        existingProduct.setStock(productDTO.getStock());
        ProductEntity savedProduct = productRepository.save(existingProduct);
        return modelMapper.map(savedProduct, ProductDTO.class);
    }

    @CacheEvict(cacheNames = CacheConfig.PRODUCTS, key = "#productId")
    public boolean deleteProductById(Long productId) {
        ProductEntity product = getProductEntityOrThrow(productId);
        productRepository.delete(product);
        return true;
    }

    @CacheEvict(cacheNames = CacheConfig.PRODUCTS, key = "#productId")
    public ProductDTO updatePartialProductById(Long productId, Map<String, Object> updates) {
        ProductEntity productEntity = getProductEntityOrThrow(productId);
        updates.forEach((fieldName, value) -> {
            if (NON_UPDATABLE_FIELDS.contains(fieldName)) return;

            Field fieldToBeUpdated = ReflectionUtils.findField(ProductEntity.class, fieldName);
            if (fieldToBeUpdated == null) return;

            fieldToBeUpdated.setAccessible(true);
            Object convertedValue = (fieldToBeUpdated.getType() == BigDecimal.class && value != null)
                    ? new BigDecimal(value.toString())
                    : value;
            ReflectionUtils.setField(fieldToBeUpdated, productEntity, convertedValue);
        });
        ProductEntity savedProduct = productRepository.save(productEntity);
        return modelMapper.map(savedProduct, ProductDTO.class);
    }

    private ProductEntity getProductEntityOrThrow(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
    }
}
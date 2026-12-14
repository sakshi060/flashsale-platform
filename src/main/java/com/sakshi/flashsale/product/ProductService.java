package com.sakshi.flashsale.product;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.ReflectionUtils;

@Service
public class ProductService {

    private static final Set<String> NON_UPDATABLE_FIELDS = Set.of("id", "createdAt");

    private final ProductRepository productRepository;
    private final ModelMapper modelMapper;

    public ProductService(ProductRepository productRepository, ModelMapper modelMapper) {
        this.productRepository = productRepository;
        this.modelMapper = modelMapper;
    }

    public Optional<ProductDTO> getProductById(Long id) {
        return productRepository.findById(id)
                .map(productEntity -> modelMapper.map(productEntity, ProductDTO.class));
    }

    public List<ProductDTO> getAllProducts() {
        List<ProductEntity> productEntities = productRepository.findAll();
        return productEntities.stream()
                .map(productEntity -> modelMapper.map(productEntity, ProductDTO.class))
                .toList();
    }

    public ProductDTO createNewProduct(ProductDTO inputProduct) {
        ProductEntity toSaveEntity = modelMapper.map(inputProduct, ProductEntity.class);
        toSaveEntity.setId(null);
        toSaveEntity.setCreatedAt(null);
        ProductEntity savedProductEntity = productRepository.save(toSaveEntity);
        return modelMapper.map(savedProductEntity, ProductDTO.class);
    }

    public Optional<ProductDTO> updateProductById(Long productId, ProductDTO productDTO) {
        return productRepository.findById(productId).map(existingProduct -> {
            existingProduct.setName(productDTO.getName());
            existingProduct.setDescription(productDTO.getDescription());
            existingProduct.setPrice(productDTO.getPrice());
            existingProduct.setStock(productDTO.getStock());
            ProductEntity savedProduct = productRepository.save(existingProduct);
            return modelMapper.map(savedProduct, ProductDTO.class);
        });
    }

    public boolean isExistsByProductId(Long productId) {
        return productRepository.existsById(productId);
    }

    public boolean deleteProductById(Long productId) {
        boolean exists = isExistsByProductId(productId);
        if (!exists) return false;
        productRepository.deleteById(productId);
        return true;
    }

    public Optional<ProductDTO> updatePartialProductById(Long productId, Map<String, Object> updates) {
        boolean exists = isExistsByProductId(productId);
        if (!exists) return Optional.empty();

        ProductEntity productEntity = productRepository.findById(productId).get();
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
        return Optional.of(modelMapper.map(savedProduct, ProductDTO.class));
    }
}
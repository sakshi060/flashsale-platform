package com.sakshi.flashsale.product;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(path = "/api/v1/products")
@Tag(name = "Products", description = "Product catalog")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping(path = "/{productId}")
    public ResponseEntity<ProductDTO> getProductById(@PathVariable(name = "productId") Long id) {
        Optional<ProductDTO> productDTO = productService.getProductById(id);
        return productDTO
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<List<ProductDTO>> getAllProducts() {
        return ResponseEntity.ok(productService.getAllProducts());
    }

    @PostMapping
    public ResponseEntity<ProductDTO> createNewProduct(@RequestBody @Valid ProductDTO inputProduct) {
        ProductDTO savedProduct = productService.createNewProduct(inputProduct);
        return new ResponseEntity<>(savedProduct, HttpStatus.CREATED);
    }

    @PutMapping(path = "/{productId}")
    public ResponseEntity<ProductDTO> updateProductById(@RequestBody @Valid ProductDTO productDTO,
                                                        @PathVariable Long productId) {
        return productService.updateProductById(productId, productDTO)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping(path = "/{productId}")
    public ResponseEntity<ProductDTO> updatePartialProductById(@RequestBody Map<String, Object> updates,
                                                               @PathVariable Long productId) {
        return productService.updatePartialProductById(productId, updates)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping(path = "/{productId}")
    public ResponseEntity<Boolean> deleteProductById(@PathVariable Long productId) {
        boolean gotDeleted = productService.deleteProductById(productId);
        if (gotDeleted) return ResponseEntity.ok(true);
        return ResponseEntity.notFound().build();
    }
}
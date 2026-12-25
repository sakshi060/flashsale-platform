package com.sakshi.flashsale.product;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sakshi.flashsale.common.PageResponse;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;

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
        return productService.getProductById(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
    }

    @GetMapping
    public ResponseEntity<PageResponse<ProductSummary>> getAllProducts(
            @RequestParam(defaultValue = "0") Integer pageNumber,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(productService.getAllProducts(pageNumber, pageSize, sortBy, sortDir));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> createNewProduct(@RequestBody @Valid ProductDTO inputProduct) {
        ProductDTO savedProduct = productService.createNewProduct(inputProduct);
        return new ResponseEntity<>(savedProduct, HttpStatus.CREATED);
    }

    @PutMapping(path = "/{productId}")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> updateProductById(@RequestBody @Valid ProductDTO productDTO,
                                                        @PathVariable Long productId) {
        return ResponseEntity.ok(productService.updateProductById(productId, productDTO));
    }

    @PatchMapping(path = "/{productId}")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> updatePartialProductById(@RequestBody Map<String, Object> updates,
                                                               @PathVariable Long productId) {
        return ResponseEntity.ok(productService.updatePartialProductById(productId, updates));
    }

    @DeleteMapping(path = "/{productId}")
    @PreAuthorize("hasAuthority('PRODUCT_DELETE')")
    public ResponseEntity<Boolean> deleteProductById(@PathVariable Long productId) {
        return ResponseEntity.ok(productService.deleteProductById(productId));
    }
}
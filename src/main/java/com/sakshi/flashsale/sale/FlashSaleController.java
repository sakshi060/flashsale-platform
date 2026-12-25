package com.sakshi.flashsale.sale;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(path = "/api/v1/flash-sales")
@Tag(name = "Flash Sales", description = "Flash sale setup and live sales")
public class FlashSaleController {

    private final FlashSaleService flashSaleService;

    public FlashSaleController(FlashSaleService flashSaleService) {
        this.flashSaleService = flashSaleService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SALE_WRITE')")
    public ResponseEntity<FlashSaleDTO> createFlashSale(@RequestBody @Valid FlashSaleDTO input) {
        FlashSaleDTO savedSale = flashSaleService.createFlashSale(input);
        return new ResponseEntity<>(savedSale, HttpStatus.CREATED);
    }

    @GetMapping(path = "/live")
    public ResponseEntity<List<FlashSaleDTO>> getLiveFlashSales() {
        return ResponseEntity.ok(flashSaleService.getLiveFlashSales());
    }

    @GetMapping(path = "/{flashSaleId}")
    public ResponseEntity<FlashSaleDTO> getFlashSaleById(@PathVariable Long flashSaleId) {
        return ResponseEntity.ok(flashSaleService.getFlashSaleById(flashSaleId));
    }
}
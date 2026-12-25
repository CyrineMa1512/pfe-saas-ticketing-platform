package com.pfesaas.platform.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCatalogServiceRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 2000) String description) {
}

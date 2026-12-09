package com.demo.department.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EmployeePageResponseDTO(List<EmployeeResponseDTO> content, Integer number, Integer size,
                                      Long totalElements, Integer totalPages, Integer numberOfElements,
                                      Boolean first, Boolean last, Boolean empty) {
    public boolean hasPageMetadata() {
        return content != null && number != null && size != null && totalElements != null && totalPages != null
                && numberOfElements != null && first != null && last != null && empty != null;
    }
}

package org.company.api.controllers.v1.models;

import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SprintPayload(@NotBlank @Size(max = 200) String name,
                            @NotNull LocalDate startDate, @NotNull LocalDate endDate) {
    @AssertTrue(message = "End date must be on or after start date.")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public boolean isDatesValid() { return startDate == null || endDate == null || !endDate.isBefore(startDate); }
}

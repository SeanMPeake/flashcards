package com.flashcards.dto.request;

import com.flashcards.model.TextLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateDeckRequest {

    @NotBlank
    @Size(max = TextLimits.MAX_TEXT_LENGTH)
    private String name;

    @Size(max = TextLimits.MAX_TEXT_LENGTH)
    private String description;

    public CreateDeckRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}

package com.flashcards.dto.request;

import com.flashcards.model.TextLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateCardRequest {

    @NotBlank
    @Size(max = TextLimits.MAX_TEXT_LENGTH)
    private String frontText;

    @NotBlank
    @Size(max = TextLimits.MAX_TEXT_LENGTH)
    private String backText;

    public CreateCardRequest() {
    }

    public String getFrontText() {
        return frontText;
    }

    public void setFrontText(String frontText) {
        this.frontText = frontText;
    }

    public String getBackText() {
        return backText;
    }

    public void setBackText(String backText) {
        this.backText = backText;
    }
}

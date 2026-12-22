package com.multitiers.client;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UiThemeTest {
    @Test void knobSlidesAndTurnsBackWithoutJumping() {
        Map<String, UiTheme.Slide> slides = new HashMap<>();
        assertEquals(1, UiTheme.slide(slides, "a", true, 1000), "a switch seen for the first time does not slide");
        assertEquals(1, UiTheme.slide(slides, "a", false, 2000));
        float middle = UiTheme.slide(slides, "a", false, 2060);
        assertEquals(middle, UiTheme.slide(slides, "a", true, 2060), 1e-4);
        assertEquals(1, UiTheme.slide(slides, "a", true, 2060 + UiTheme.SLIDE_MS));
    }
}

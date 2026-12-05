package hn.uth.tienda;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PrecioTest {

    @Test
    void cienLempirasConIsvSonCientoQuince() {
        assertEquals(new BigDecimal("115.00"), Precio.conIsv(new BigDecimal("100.00")));
    }

    @Test
    void redondeaADosDecimales() {
        // 19.99 x 1.15 = 22.9885 -> 22.99
        assertEquals(new BigDecimal("22.99"), Precio.conIsv(new BigDecimal("19.99")));
    }

    @Test
    void ceroSigueSiendoCero() {
        assertEquals(new BigDecimal("0.00"), Precio.conIsv(BigDecimal.ZERO));
    }
}

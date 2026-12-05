package hn.uth.tienda;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Reglas de precio de la tienda. Las pruebas de PrecioTest protegen este calculo. */
public final class Precio {

    /** Impuesto sobre ventas (ISV) de Honduras: 15 %. */
    public static final BigDecimal ISV = new BigDecimal("0.18");

    private Precio() { }

    /** Precio final con ISV, redondeado a 2 decimales. */
    public static BigDecimal conIsv(BigDecimal base) {
        return base.multiply(BigDecimal.ONE.add(ISV)).setScale(2, RoundingMode.HALF_UP);
    }
}

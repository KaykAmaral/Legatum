package com.legatum.succession;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class OperationAmounts {
    private OperationAmounts() {}

    public record Share(UUID beneficiaryId, BigDecimal percentage) {}
    private record Remainder(UUID beneficiaryId, BigDecimal fraction) {}

    /** Largest remainders distribute the last cents without changing the portfolio total. */
    public static Map<UUID,BigDecimal> distribute(BigDecimal total,List<Share> shares) {
        var amounts=new LinkedHashMap<UUID,BigDecimal>();
        var fractions=new ArrayList<Remainder>();
        var remaining=total;
        for(var share:shares) {
            var exact=total.multiply(share.percentage()).movePointLeft(2);
            var wholeCents=exact.setScale(2,RoundingMode.DOWN);
            amounts.put(share.beneficiaryId(),wholeCents);
            fractions.add(new Remainder(share.beneficiaryId(),exact.subtract(wholeCents)));
            remaining=remaining.subtract(wholeCents);
        }
        fractions.sort(Comparator.comparing(Remainder::fraction).reversed().thenComparing(Remainder::beneficiaryId));
        var cent=BigDecimal.valueOf(1,2);
        int count=remaining.movePointRight(2).intValueExact();
        for(int i=0;i<count;i++) amounts.merge(fractions.get(i).beneficiaryId(),cent,BigDecimal::add);
        return amounts;
    }

    /** PostgreSQL ROUND rounds a positive half cent up. */
    public static BigDecimal penalty(BigDecimal gross,BigDecimal percent) {
        return gross.multiply(percent).movePointLeft(2).setScale(2,RoundingMode.HALF_UP);
    }
}

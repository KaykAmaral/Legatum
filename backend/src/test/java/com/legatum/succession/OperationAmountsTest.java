package com.legatum.succession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OperationAmountsTest {
    @Test void smallPortfoliosDistributeEveryCentExactlyOnce() {
        var a=new UUID(0,1);
        var b=new UUID(0,2);
        var c=new UUID(0,3);
        var shares=List.of(new OperationAmounts.Share(b,new BigDecimal("33.3333")),
                new OperationAmounts.Share(a,new BigDecimal("33.3333")),
                new OperationAmounts.Share(c,new BigDecimal("33.3334")));
        var amounts=OperationAmounts.distribute(new BigDecimal("0.02"),shares);
        assertEquals(new BigDecimal("0.01"),amounts.get(a));
        assertEquals(new BigDecimal("0.00"),amounts.get(b));
        assertEquals(new BigDecimal("0.01"),amounts.get(c));
    }
}

package com.hmdp.service;
import com.hmdp.mapper.*;import org.junit.jupiter.api.*;import org.mockito.Mockito;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.test.util.ReflectionTestUtils;import static org.junit.jupiter.api.Assertions.*;import static org.mockito.ArgumentMatchers.*;
class TeaOrderServiceTest {
 private TeaOrderService service;private JdbcTemplate jdbc;
 @BeforeEach void init(){service=new TeaOrderService();jdbc=Mockito.mock(JdbcTemplate.class);ReflectionTestUtils.setField(service,"jdbc",jdbc);ReflectionTestUtils.setField(service,"orderMapper",Mockito.mock(TeaOrderMapper.class));ReflectionTestUtils.setField(service,"itemMapper",Mockito.mock(TeaOrderItemMapper.class));ReflectionTestUtils.setField(service,"cartMapper",Mockito.mock(CartItemMapper.class));}
 @Test void rejectsUnknownOptions(){assertThrows(IllegalArgumentException.class,()->service.validateOptions("十二分糖","去冰"));assertDoesNotThrow(()->service.validateOptions("五分糖","少冰"));}
 @Test void rejectsIllegalCustomerTransition(){Mockito.when(jdbc.update(anyString(),any(Object[].class))).thenReturn(0);assertThrows(IllegalStateException.class,()->service.customerTransition(2L,99L,10,20));}
 @Test void operatorTransitionRequiresShopPermissionAndState(){Mockito.when(jdbc.update(anyString(),any(Object[].class))).thenReturn(0);assertThrows(IllegalStateException.class,()->service.operatorTransition(2L,99L,20,30));}
}

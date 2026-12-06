package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.service.impl.VoucherOrderServiceImpl;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfSystemProperty(named = "tea.benchmark", matches = "true")
class SeckillBenchmarkTest {
    private static final long VOUCHER_ID = 900001L;
    private static final int REQUESTS = 1000;
    private static final int CONCURRENCY = 100;

    @Autowired private VoucherOrderServiceImpl service;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StringRedisTemplate redis;
    private final Queue<Long> orderIds = new ConcurrentLinkedQueue<>();

    @BeforeEach
    void prepare() {
        jdbc.update("DELETE FROM tb_voucher_order WHERE voucher_id=?", VOUCHER_ID);
        jdbc.update("DELETE FROM tb_seckill_voucher WHERE voucher_id=?", VOUCHER_ID);
        jdbc.update("INSERT INTO tb_seckill_voucher(voucher_id,stock,begin_time,end_time) VALUES(?,?,DATE_SUB(NOW(),INTERVAL 1 DAY),DATE_ADD(NOW(),INTERVAL 1 DAY))", VOUCHER_ID, REQUESTS);
        redis.delete("seckill:order:" + VOUCHER_ID);
        redis.opsForValue().set("seckill:stock:" + VOUCHER_ID, String.valueOf(REQUESTS));
        redis.opsForValue().set("seckill:begin:" + VOUCHER_ID, "0");
        redis.opsForValue().set("seckill:end:" + VOUCHER_ID, String.valueOf(System.currentTimeMillis() + 3600000));
    }

    @Test
    void benchmarkAtLeastOncePipeline() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENCY);
        CountDownLatch ready = new CountDownLatch(CONCURRENCY);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(REQUESTS);
        AtomicInteger accepted = new AtomicInteger();
        for (int i = 0; i < REQUESTS; i++) {
            final long uid = 9000000L + i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    UserDTO user = new UserDTO();
                    user.setId(uid);
                    UserHolder.saveUser(user);
                    Result result = service.seckillVoucher(VOUCHER_ID);
                    if (Boolean.TRUE.equals(result.getSuccess())) {
                        accepted.incrementAndGet();
                        Map<?, ?> data = (Map<?, ?>) result.getData();
                        orderIds.add(((Number) data.get("orderId")).longValue());
                    }
                } catch (Exception ignored) {
                } finally {
                    UserHolder.removeUser();
                    done.countDown();
                }
            });
        }
        ready.await();
        long begin = System.nanoTime();
        start.countDown();
        assertTrue(done.await(60, TimeUnit.SECONDS));
        long acceptedAt = System.nanoTime();
        pool.shutdown();

        long deadline = System.nanoTime() + Duration.ofSeconds(120).toNanos();
        int persisted = 0;
        while (System.nanoTime() < deadline) {
            persisted = jdbc.queryForObject("SELECT COUNT(*) FROM tb_voucher_order WHERE voucher_id=?", Integer.class, VOUCHER_ID);
            if (persisted == accepted.get()) break;
            Thread.sleep(100);
        }
        long finished = System.nanoTime();
        double acceptSeconds = (acceptedAt - begin) / 1_000_000_000d;
        double endSeconds = (finished - begin) / 1_000_000_000d;
        System.out.printf(Locale.ROOT,
                "BENCHMARK_RESULT requests=%d concurrency=%d accepted=%d persisted=%d acceptSeconds=%.3f acceptQps=%.1f endToEndSeconds=%.3f endToEndQps=%.1f%n",
                REQUESTS, CONCURRENCY, accepted.get(), persisted, acceptSeconds,
                accepted.get() / acceptSeconds, endSeconds, persisted / endSeconds);
        assertEquals(REQUESTS, accepted.get());
        assertEquals(REQUESTS, persisted);
    }

    @AfterEach
    void cleanup() {
        for (Long id : orderIds) {
            redis.delete("seckill:event:" + id);
            redis.opsForZSet().remove("seckill:outbox:pending", id.toString());
        }
        redis.delete(Arrays.asList("seckill:order:" + VOUCHER_ID, "seckill:stock:" + VOUCHER_ID,
                "seckill:begin:" + VOUCHER_ID, "seckill:end:" + VOUCHER_ID));
        jdbc.update("DELETE FROM tb_voucher_order WHERE voucher_id=?", VOUCHER_ID);
        jdbc.update("DELETE FROM tb_seckill_voucher WHERE voucher_id=?", VOUCHER_ID);
    }
}

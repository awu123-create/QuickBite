/*
 * 测试数据：
 * - 已送达、未评价的订单 1003 属于顾客 1；评价请求使用 rating=5、comment="  Great  "，
 *   并按顺序提交两张路径 quickbite-media/reviews/2026/12/uuid-1.jpg 与 uuid-2.jpg。
 * - Mockito 替身负责返回订单资格、评价存在性与写入后的 Review 快照。
 * - 非法场景分别使用 rating=0、外部 URL、超过 6 张图片、缺失订单、其他顾客、
 *   未送达状态、已存在评价以及主键并发冲突。
 *
 * 期望结果：
 * - 合法请求写入一条评价和两张顺序图片，返回去除首尾空白后的评价快照。
 * - imageUrls 为空且评论为空白时允许提交，不写任何图片记录。
 * - 评分、图片路径或数量非法返回 400，且不访问持久化仓储。
 * - 订单不存在返回 404，非订单所有者返回 403，未送达与重复评价返回 409。
 * - 单层评价图片路径不符合上传接口的 year/month 归档规则，返回 400。
 * - 数据库主键冲突映射为 409；共运行 10 个测试，期望 10 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 ReviewRepository 与 ReviewOrderQueryRepository 替身。
 * 2. 调用 ReviewService.createReview，断言返回值、异常状态码与仓储交互。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.review.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.media.MediaReferencePolicy;
import com.quickbite.modules.order.OrderStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

/**
 * 验证评价参数校验、订单资格、重复提交保护与评价图片写入顺序。
 */
@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-26T08:30:00Z");
    private static final List<String> IMAGE_URLS =
            List.of("quickbite-media/reviews/2026/12/uuid-1.jpg", "quickbite-media/reviews/2026/12/uuid-2.jpg");

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private ReviewOrderQueryRepository reviewOrderQueryRepository;

    private ReviewService reviewService;

    /** 初始化使用替身仓储的评价事务服务。 */
    @BeforeEach
    void setUp() {
        reviewService = new ReviewService(
                reviewRepository, reviewOrderQueryRepository, new MediaReferencePolicy("quickbite-media"));
    }

    /** 合法评价必须写一条评价和按提交顺序排列的图片元数据。 */
    @Test
    void createsReviewWithOrderedImages() {
        stubDeliveredOrder(1L);
        when(reviewRepository.existsByOrderId(1003L)).thenReturn(false);
        when(reviewRepository.createReview(1003L, 5, "Great")).thenReturn(new Review(1003L, 5, "Great", CREATED_AT));

        ReviewView review = reviewService.createReview(1L, 1003L, new ReviewCreateRequest(5, "  Great  ", IMAGE_URLS));

        assertEquals(1003L, review.orderId());
        assertEquals(5, review.rating());
        assertEquals("Great", review.comment());
        assertEquals(IMAGE_URLS, review.imageUrls());
        assertEquals(CREATED_AT, review.createdAt());
        verify(reviewRepository).createImages(1003L, IMAGE_URLS);
    }

    /** 空图片列表与空白评论必须被允许，评论归一化为 null。 */
    @Test
    void acceptsEmptyImagesAndBlankComment() {
        stubDeliveredOrder(1L);
        when(reviewRepository.existsByOrderId(1003L)).thenReturn(false);
        when(reviewRepository.createReview(1003L, 4, null)).thenReturn(new Review(1003L, 4, null, CREATED_AT));

        ReviewView review = reviewService.createReview(1L, 1003L, new ReviewCreateRequest(4, "   ", List.of()));

        assertNull(review.comment());
        assertEquals(List.of(), review.imageUrls());
        verify(reviewRepository).createImages(1003L, List.of());
    }

    /** 非法评分必须在访问数据库前返回 400。 */
    @Test
    void rejectsInvalidRatingBeforeRepositoryAccess() {
        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(1L, 1003L, new ReviewCreateRequest(0, null, List.of())));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(reviewRepository, reviewOrderQueryRepository);
    }

    /** 外部 URL 或前缀不匹配的图片路径必须返回 400。 */
    @Test
    void rejectsUncontrolledImagePath() {
        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(
                        1L, 1003L, new ReviewCreateRequest(5, null, List.of("https://cdn.example.com/review.jpg"))));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(reviewRepository, reviewOrderQueryRepository);
    }

    /** 评价图片必须来自上传接口的 reviews/{year}/{month}/ 受控路径。 */
    @Test
    void rejectsFlatReviewImagePath() {
        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(
                        1L, 1003L, new ReviewCreateRequest(5, null, List.of("quickbite-media/reviews/uuid.jpg"))));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(reviewRepository, reviewOrderQueryRepository);
    }

    /** 图片数量超过 6 张时必须返回 400。 */
    @Test
    void rejectsMoreThanSixImages() {
        List<String> tooMany = List.of(
                "quickbite-media/reviews/1.jpg",
                "quickbite-media/reviews/2.jpg",
                "quickbite-media/reviews/3.jpg",
                "quickbite-media/reviews/4.jpg",
                "quickbite-media/reviews/5.jpg",
                "quickbite-media/reviews/6.jpg",
                "quickbite-media/reviews/7.jpg");

        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(1L, 1003L, new ReviewCreateRequest(5, null, tooMany)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        verifyNoInteractions(reviewRepository, reviewOrderQueryRepository);
    }

    /** 订单不存在时必须返回 404 且不写评价。 */
    @Test
    void reportsNotFoundForMissingOrder() {
        when(reviewOrderQueryRepository.findByOrderId(9999L)).thenReturn(Optional.empty());

        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(1L, 9999L, new ReviewCreateRequest(5, null, List.of())));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
        verifyNoInteractions(reviewRepository);
    }

    /** 非订单所有者不得评价该订单。 */
    @Test
    void rejectsReviewFromAnotherCustomer() {
        when(reviewOrderQueryRepository.findByOrderId(1003L))
                .thenReturn(Optional.of(new ReviewOrderQueryRepository.OrderEligibility(1L, OrderStatus.DELIVERED)));

        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(2L, 1003L, new ReviewCreateRequest(5, null, List.of())));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
        verifyNoInteractions(reviewRepository);
    }

    /** 未送达订单不得提交评价。 */
    @Test
    void rejectsReviewForUndeliveredOrder() {
        when(reviewOrderQueryRepository.findByOrderId(1011L))
                .thenReturn(Optional.of(new ReviewOrderQueryRepository.OrderEligibility(5L, OrderStatus.DELIVERING)));

        ReviewException exception = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(5L, 1011L, new ReviewCreateRequest(5, null, List.of())));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verifyNoInteractions(reviewRepository);
    }

    /** 已存在评价与主键并发冲突都必须映射为 409。 */
    @Test
    void mapsExistingAndConcurrentDuplicateReviewsTo409() {
        stubDeliveredOrder(1L);
        when(reviewRepository.existsByOrderId(1003L)).thenReturn(true);

        ReviewException existing = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(1L, 1003L, new ReviewCreateRequest(5, null, List.of())));
        assertEquals(HttpStatus.CONFLICT, existing.status());
        verify(reviewRepository, never()).createReview(1003L, 5, null);

        when(reviewRepository.existsByOrderId(1003L)).thenReturn(false);
        when(reviewRepository.createReview(1003L, 5, null))
                .thenThrow(new DuplicateKeyException("review order_id already exists"));

        ReviewException concurrent = assertThrows(
                ReviewException.class,
                () -> reviewService.createReview(1L, 1003L, new ReviewCreateRequest(5, null, List.of())));
        assertEquals(HttpStatus.CONFLICT, concurrent.status());
        assertEquals(40900, concurrent.code());
    }

    private void stubDeliveredOrder(long ownerUserId) {
        when(reviewOrderQueryRepository.findByOrderId(1003L))
                .thenReturn(Optional.of(
                        new ReviewOrderQueryRepository.OrderEligibility(ownerUserId, OrderStatus.DELIVERED)));
    }
}

package com.quickbite.modules.review.internal;

import com.quickbite.platform.persistence.JdbcTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 评价运行时对象 {@link Review}、{@link ReviewImage} 与 {@code review}、
 * {@code review_image} 表的持久化映射。
 */
@Repository
public class ReviewRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public ReviewRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * @param orderId 订单 ID
     * @return 该订单评价
     */
    public Optional<Review> findByOrderId(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT order_id, rating, comment, created_at
                          FROM review
                         WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> new Review(
                        resultSet.getLong("order_id"),
                        resultSet.getInt("rating"),
                        resultSet.getString("comment"),
                        JdbcTime.instant(resultSet, "created_at")))
                .optional();
    }

    /**
     * 判断订单是否已经提交评价。
     *
     * @param orderId 订单 ID
     * @return 已存在评价时返回 {@code true}
     */
    public boolean existsByOrderId(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT EXISTS (
                            SELECT 1
                              FROM review
                             WHERE order_id = :orderId
                        )
                        """)
                .param("orderId", orderId)
                .query(Boolean.class)
                .single();
    }

    /**
     * @param orderId 订单 ID
     * @return 按 {@code sort_order} 排序的评价图片元数据
     */
    public List<ReviewImage> findImagesByOrderId(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT image_id, order_id, image_url, sort_order, created_at
                          FROM review_image
                         WHERE order_id = :orderId
                         ORDER BY sort_order, image_id
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapReviewImage(resultSet))
                .list();
    }

    /**
     * 写入评价并返回数据库生成的创建时间。
     *
     * @param orderId 订单 ID
     * @param rating 1 至 5 星评分
     * @param comment 可空文字评价
     * @return 新评价对象
     */
    public Review createReview(long orderId, int rating, String comment) {
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO review (order_id, rating, comment, created_at)
                        VALUES (:orderId, :rating, :comment, NOW())
                        """)
                .param("orderId", orderId)
                .param("rating", rating)
                .param("comment", comment)
                .update();
        if (inserted != 1) {
            throw new IllegalStateException("Review row was not inserted.");
        }
        return findByOrderId(orderId)
                .orElseThrow(() -> new IllegalStateException("Inserted review row was not found."));
    }

    /**
     * 按数组顺序批量写入评价图片路径。
     *
     * @param orderId 订单 ID
     * @param imageUrls 图片对象路径列表
     * @return 新创建的图片元数据
     */
    @Transactional
    public List<ReviewImage> createImages(long orderId, List<String> imageUrls) {
        List<ReviewImage> created = new ArrayList<>(imageUrls.size());
        for (int sortOrder = 0; sortOrder < imageUrls.size(); sortOrder++) {
            created.add(createImage(orderId, imageUrls.get(sortOrder), sortOrder));
        }
        return List.copyOf(created);
    }

    private ReviewImage createImage(long orderId, String imageUrl, int sortOrder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO review_image (order_id, image_url, sort_order, created_at)
                        VALUES (:orderId, :imageUrl, :sortOrder, NOW())
                        """)
                .param("orderId", orderId)
                .param("imageUrl", imageUrl)
                .param("sortOrder", sortOrder)
                .update(keyHolder, "image_id");
        if (inserted != 1) {
            throw new IllegalStateException("Review image row was not inserted.");
        }
        Number generatedId = Objects.requireNonNull(keyHolder.getKey(), "review_image image_id was not generated.");
        return jdbcClient
                .sql(
                        """
                        SELECT image_id, order_id, image_url, sort_order, created_at
                          FROM review_image
                         WHERE image_id = :imageId
                        """)
                .param("imageId", generatedId.longValue())
                .query((resultSet, rowNumber) -> mapReviewImage(resultSet))
                .optional()
                .orElseThrow(() -> new IllegalStateException("Inserted review image was not found."));
    }

    private static ReviewImage mapReviewImage(ResultSet resultSet) throws SQLException {
        return new ReviewImage(
                resultSet.getLong("image_id"),
                resultSet.getLong("order_id"),
                resultSet.getString("image_url"),
                resultSet.getInt("sort_order"),
                JdbcTime.instant(resultSet, "created_at"));
    }
}

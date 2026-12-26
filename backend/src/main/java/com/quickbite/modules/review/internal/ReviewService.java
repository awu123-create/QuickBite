package com.quickbite.modules.review.internal;

import com.quickbite.modules.order.OrderStatus;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 送达订单评价与多图路径元数据写入事务服务。
 */
@Service
public class ReviewService {

    private static final int MAX_IMAGES = 6;
    private static final int MAX_COMMENT_LENGTH = 500;
    private static final int MAX_IMAGE_URL_LENGTH = 255;
    private static final String REVIEW_IMAGE_PREFIX = "quickbite-media/reviews/";

    private final ReviewRepository reviewRepository;
    private final ReviewOrderQueryRepository reviewOrderQueryRepository;

    /**
     * @param reviewRepository 评价与晒图持久化仓储
     * @param reviewOrderQueryRepository 订单所有者与状态资格查询
     */
    public ReviewService(ReviewRepository reviewRepository, ReviewOrderQueryRepository reviewOrderQueryRepository) {
        this.reviewRepository = reviewRepository;
        this.reviewOrderQueryRepository = reviewOrderQueryRepository;
    }

    /**
     * 校验订单所有权、送达状态与图片路径后，在同一事务写入评价与有序晒图。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @param request 评价内容
     * @return 已创建评价快照
     */
    @Transactional
    public ReviewView createReview(long userId, long orderId, ReviewCreateRequest request) {
        requirePositiveId(userId, "userId");
        requirePositiveId(orderId, "orderId");
        if (request == null) {
            throw ReviewException.badRequest("Review request is required.");
        }

        int rating = requireRating(request.rating());
        String comment = normalizeComment(request.comment());
        List<String> imageUrls = validateImageUrls(request.imageUrls());

        ReviewOrderQueryRepository.OrderEligibility order = reviewOrderQueryRepository
                .findByOrderId(orderId)
                .orElseThrow(() -> ReviewException.notFound("Order not found."));
        if (order.ownerUserId() != userId) {
            throw ReviewException.forbidden("Order access denied.");
        }
        if (order.status() != OrderStatus.DELIVERED) {
            throw ReviewException.conflict("Only delivered orders can be reviewed.");
        }
        if (reviewRepository.existsByOrderId(orderId)) {
            throw ReviewException.conflict("Review already submitted.");
        }

        Review review;
        try {
            review = reviewRepository.createReview(orderId, rating, comment);
        } catch (DuplicateKeyException exception) {
            throw ReviewException.conflict("Review already submitted.");
        }
        reviewRepository.createImages(orderId, imageUrls);
        return new ReviewView(orderId, review.rating(), review.comment(), imageUrls, review.createdAt());
    }

    private static int requireRating(Integer rating) {
        if (rating == null || rating < 1 || rating > 5) {
            throw ReviewException.badRequest("rating must be between 1 and 5.");
        }
        return rating;
    }

    private static String normalizeComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }
        if (comment.length() > MAX_COMMENT_LENGTH) {
            throw ReviewException.badRequest("comment must be at most 500 characters.");
        }
        return comment.trim();
    }

    private static List<String> validateImageUrls(List<String> imageUrls) {
        if (imageUrls == null) {
            return List.of();
        }
        if (imageUrls.size() > MAX_IMAGES) {
            throw ReviewException.badRequest("A review can include at most 6 images.");
        }
        List<String> validated = new ArrayList<>(imageUrls.size());
        for (String imageUrl : imageUrls) {
            if (!isControlledReviewImagePath(imageUrl)) {
                throw ReviewException.badRequest("Image path is outside the controlled review prefix.");
            }
            validated.add(imageUrl);
        }
        return List.copyOf(validated);
    }

    private static boolean isControlledReviewImagePath(String imageUrl) {
        return imageUrl != null
                && !imageUrl.isBlank()
                && imageUrl.length() <= MAX_IMAGE_URL_LENGTH
                && imageUrl.startsWith(REVIEW_IMAGE_PREFIX)
                && !imageUrl.contains("..")
                && !imageUrl.contains("://")
                && !imageUrl.contains("\\")
                && !imageUrl.startsWith("/")
                && imageUrl.chars().noneMatch(Character::isWhitespace);
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw ReviewException.badRequest("Invalid " + parameterName + ".");
        }
    }
}

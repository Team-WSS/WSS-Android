package com.into.websoso.data.feed.mapper

import com.into.websoso.core.network.datasource.feed.model.response.CommentResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.CommentsResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedsResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.PopularFeedsResponseDto
import com.into.websoso.data.feed.model.CommentEntity
import com.into.websoso.data.feed.model.CommentsEntity
import com.into.websoso.data.feed.model.FeedDetailEntity
import com.into.websoso.data.feed.model.FeedEntity
import com.into.websoso.data.feed.model.FeedsEntity
import com.into.websoso.data.feed.model.LinkedCollectionEntity
import com.into.websoso.data.feed.model.PopularFeedsEntity

fun FeedsResponseDto.toData(): FeedsEntity =
    FeedsEntity(
        isLoadable = isLoadable,
        feeds = feeds.map { it.toData() },
        // TODO: FeedsCount 수집해야함. 어느 API에서 오는지..?
        feedsCount = 0,
    )

fun FeedDetailResponseDto.toData(): FeedDetailEntity =
    FeedDetailEntity(
        id = feedId,
        content = feedContent,
        createdDate = createdDate,
        isModified = isModified,
        isSpoiler = isSpoiler,
        isPublic = isPublic,
        isLiked = isLiked,
        likeCount = likeCount,
        commentCount = commentCount,
        isMyFeed = isMyFeed,
        images = images,
        imageCount = images.size,
        user = FeedDetailEntity.UserEntity(
            id = userId,
            nickname = nickname,
            avatarImage = avatarImage,
        ),
        novel = novelId?.let { id ->
            FeedDetailEntity.NovelEntity(
                id = id,
                title = title.orEmpty(),
                rating = novelRating,
                ratingCount = novelRatingCount ?: 0,
                genre = novelGenre.orEmpty(),
                feedWriterNovelRating = feedWriterNovelRating,
                thumbnail = novelThumbnailImage.orEmpty(),
                author = novelAuthor.orEmpty(),
                description = novelDescription.orEmpty(),
            )
        },
        collection = collection?.toData(),
    )

/**
 * 사용 가능하다고 해도 ID나 이름이 없으면 이동하거나 보여줄 수 없어 사용 불가로 봅니다.
 */
fun FeedDetailCollectionResponseDto.toData(): FeedDetailEntity.CollectionEntity {
    val id = collectionId
    val name = collectionName
    if (isAvailable != true || id == null || name == null) return FeedDetailEntity.CollectionEntity.Unavailable
    return FeedDetailEntity.CollectionEntity.Available(
        id = id,
        name = name,
        description = collectionDescription,
        novelCount = novelCount ?: 0,
        novelImages = novelImages.orEmpty(),
    )
}

fun FeedResponseDto.toData(): FeedEntity =
    FeedEntity(
        user = FeedEntity.UserEntity(
            id = userId,
            nickname = nickname,
            avatarImage = avatarImage,
        ),
        createdDate = createdDate,
        id = feedId,
        content = feedContent,
        likeCount = likeCount,
        isLiked = isLiked,
        commentCount = commentCount,
        isModified = isModified,
        isSpoiler = isSpoiler,
        isMyFeed = isMyFeed,
        isPublic = isPublic,
        images = thumbnailUrl?.let { listOf(it) } ?: emptyList(),
        imageCount = imageCount,
        novel = FeedEntity.NovelEntity(
            id = novelId,
            title = title,
            rating = novelRating,
            ratingCount = novelRatingCount,
        ),
        genreName = genreName,
        userNovelRating = userNovelRating,
        feedWriterNovelRating = feedWriterNovelRating,
        collection = collection?.toData(),
    )

/**
 * 사용 가능하다고 해도 ID나 이름이 없으면 이동하거나 보여줄 수 없어 사용 불가로 봅니다.
 */
fun FeedCollectionResponseDto.toData(): LinkedCollectionEntity {
    val id = collectionId
    val name = collectionName
    if (isAvailable != true || id == null || name == null) return LinkedCollectionEntity.Unavailable
    return LinkedCollectionEntity.Available(
        id = id,
        name = name,
        novelCount = novelCount ?: 0,
    )
}

fun CommentsResponseDto.toData(): CommentsEntity =
    CommentsEntity(
        comments = comments.map { it.toData() },
        commentsCount = commentsCount,
    )

fun CommentResponseDto.toData(): CommentEntity =
    CommentEntity(
        user = FeedEntity.UserEntity(
            id = userId,
            nickname = nickname,
            avatarImage = avatarImage,
        ),
        commentContent = commentContent,
        commentId = commentId,
        createdDate = createdDate,
        isModified = isModified,
        isMyComment = isMyComment,
        isBlocked = isBlocked,
        isHidden = isHidden,
        isSpoiler = isSpoiler,
    )

fun PopularFeedsResponseDto.toData(): PopularFeedsEntity =
    PopularFeedsEntity(
        popularFeeds = popularFeeds.map { feed ->
            PopularFeedsEntity.PopularFeedEntity(
                feedId = feed.feedId,
                feesContent = feed.feedContent,
                likeCount = feed.likeCount,
                commentCount = feed.commentCount,
                isSpoiler = feed.isSpoiler,
            )
        },
    )

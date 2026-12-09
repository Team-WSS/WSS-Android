package com.into.websoso.data.repository

import com.into.websoso.data.library.LibraryChanges
import com.into.websoso.data.mapper.toData
import com.into.websoso.data.model.NovelRatingEntity
import com.into.websoso.data.remote.api.UserNovelApi
import javax.inject.Inject

class UserNovelRepository
    @Inject
    constructor(
        private val userNovelApi: UserNovelApi,
    ) {
        suspend fun deleteUserNovel(novelId: Long) {
            LibraryChanges.write { userNovelApi.deleteUserNovel(novelId) }
        }

        suspend fun fetchNovelRating(novelId: Long): NovelRatingEntity = userNovelApi.fetchNovelRating(novelId).toData()

        suspend fun saveNovelRating(
            novelRatingEntity: NovelRatingEntity,
            isAlreadyRated: Boolean,
        ) {
            LibraryChanges.write {
                if (isAlreadyRated) {
                    userNovelApi.putNovelRating(novelRatingEntity.novelId!!, novelRatingEntity.toData())
                } else {
                    userNovelApi.postNovelRating(novelRatingEntity.toData())
                }
            }
        }
    }

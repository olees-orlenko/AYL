package com.tuberosus.ayl.data.repository

import com.tuberosus.ayl.data.mapper.toNews
import com.tuberosus.ayl.data.mapper.toNewsDto
import com.tuberosus.ayl.data.remote.firestore.FirestoreRemoteDataSource
import com.tuberosus.ayl.data.remote.firestore.dto.NewsDto
import com.tuberosus.ayl.data.remote.firestore.getCollection
import com.tuberosus.ayl.data.remote.firestore.getDocument
import com.tuberosus.ayl.domain.model.news.News
import com.tuberosus.ayl.domain.repository.NewsRepository
import com.tuberosus.ayl.domain.util.Result
import com.tuberosus.ayl.domain.util.map
import kotlinx.coroutines.flow.Flow

class NewsRepositoryImpl(
    private val firestoreRemoteDataSource: FirestoreRemoteDataSource
) : NewsRepository {
    private val cache = CollectionCache {
        firestoreRemoteDataSource.getCollection<NewsDto>(NEWS_COLLECTION)
            .map { list -> list.map { it.toNews() }.sortedByDescending { it.date } }
    }

    override fun observeNews(): Flow<Result<List<News>>> = cache.observe()

    override suspend fun refreshNewsIfStale() = cache.refreshIfStale()

    override suspend fun getNews(): Result<List<News>> = cache.get()

    override suspend fun getNewsById(newsId: String): Result<News> {
        cache.find { it.id == newsId }?.let { return Result.Success(it) }

        return firestoreRemoteDataSource
            .getDocument<NewsDto>(
                collection = NEWS_COLLECTION,
                documentId = newsId
            )
            .map { newsDto ->
                newsDto.toNews()
            }
    }

    override suspend fun saveNews(news: News): Result<Unit> {
        return firestoreRemoteDataSource.saveDocument(
            collection = NEWS_COLLECTION,
            data = news.toNewsDto(),
            merge = true
        ).also { if (it is Result.Success) cache.invalidate() }
    }

    override suspend fun deleteNews(newsId: String): Result<Unit> {
        return firestoreRemoteDataSource.deleteDocument(
            collection = NEWS_COLLECTION,
            documentId = newsId,
        ).also { if (it is Result.Success) cache.invalidate() }
    }

    companion object {
        private const val NEWS_COLLECTION = "News"
    }
}

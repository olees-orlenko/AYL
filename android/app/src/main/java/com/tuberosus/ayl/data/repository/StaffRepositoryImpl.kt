package com.tuberosus.ayl.data.repository

import com.tuberosus.ayl.data.mapper.toStaff
import com.tuberosus.ayl.data.mapper.toStaffDto
import com.tuberosus.ayl.data.remote.firestore.FirestoreRemoteDataSource
import com.tuberosus.ayl.data.remote.firestore.dto.StaffDto
import com.tuberosus.ayl.data.remote.firestore.getCollection
import com.tuberosus.ayl.domain.model.staff.Staff
import com.tuberosus.ayl.domain.repository.StaffRepository
import com.tuberosus.ayl.domain.util.Result
import com.tuberosus.ayl.domain.util.map
import kotlinx.coroutines.flow.Flow

class StaffRepositoryImpl(
    private val firestoreRemoteDataSource: FirestoreRemoteDataSource
) : StaffRepository {
    private val cache = CollectionCache {
        firestoreRemoteDataSource.getCollection<StaffDto>(STAFF_COLLECTION)
            .map { list -> list.map { it.toStaff() } }
    }

    override fun observeStaff(): Flow<Result<List<Staff>>> = cache.observe()

    override suspend fun refreshStaffIfStale() = cache.refreshIfStale()

    override suspend fun getStaff(): Result<List<Staff>> = cache.get()

    override suspend fun saveStaff(staff: Staff): Result<Unit> {
        return firestoreRemoteDataSource.saveDocument(
            collection = STAFF_COLLECTION,
            data = staff.toStaffDto()
        ).also { if (it is Result.Success) cache.invalidate() }
    }

    override suspend fun deleteStaff(staffId: String): Result<Unit> {
        return firestoreRemoteDataSource.deleteDocument(
            collection = STAFF_COLLECTION,
            documentId = staffId,
        ).also { if (it is Result.Success) cache.invalidate() }
    }

    companion object {
        private const val STAFF_COLLECTION = "Staff"
    }
}

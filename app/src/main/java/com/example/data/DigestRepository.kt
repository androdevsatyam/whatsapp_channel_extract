package com.example.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DigestRepository(private val digestDao: DigestDao) {
    val allDigests: Flow<List<DigestEntity>> = digestDao.observeAllDigests()

    fun observeDigest(id: Long): Flow<DigestEntity?> = digestDao.observeDigestById(id)

    suspend fun getDigest(id: Long): DigestEntity? = digestDao.getDigestById(id)

    suspend fun saveDigest(digest: DigestEntity): Long = digestDao.insertDigest(digest)

    suspend fun updateDigest(digest: DigestEntity) = digestDao.updateDigest(digest)

    suspend fun deleteDigest(digest: DigestEntity) {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(digest.pdfFilePath)
                if (file.exists()) file.delete()
            }
            digestDao.deleteDigestById(digest.id)
        }
    }
}

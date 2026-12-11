/*
 *    Copyright 2024 Adetunji Dahunsi
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package com.tunjid.heron.data.database.daos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.tunjid.heron.data.core.types.LinkedRecordUri
import com.tunjid.heron.data.database.entities.LinkedRecordEntity
import com.tunjid.heron.data.database.entities.PopulatedLinkedRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LinkedRecordDao {

    @Query(
        """
            SELECT
                linkedRecords.*,
                profiles.did as author_did,
                profiles.handle as author_handle,
                profiles.displayName as author_displayName,
                profiles.avatar as author_avatar
            FROM linkedRecords
            INNER JOIN profiles
                ON linkedRecords.authorId = profiles.did
            WHERE linkedRecords.uri = :uri
        """,
    )
    fun linkedRecord(
        uri: LinkedRecordUri,
    ): Flow<PopulatedLinkedRecordEntity?>

    @Query(
        """
            SELECT
                linkedRecords.*,
                profiles.did as author_did,
                profiles.handle as author_handle,
                profiles.displayName as author_displayName,
                profiles.avatar as author_avatar
            FROM linkedRecords
            INNER JOIN profiles
                ON linkedRecords.authorId = profiles.did
            WHERE linkedRecords.uri IN (:uris)
        """,
    )
    fun linkedRecords(
        uris: Collection<LinkedRecordUri>,
    ): Flow<List<PopulatedLinkedRecordEntity>>

    @Upsert
    suspend fun upsertLinkedRecords(
        entities: List<LinkedRecordEntity>,
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnoreLinkedRecords(
        entities: List<LinkedRecordEntity>,
    )

    @Query(
        """
            DELETE FROM linkedRecords
            WHERE uri = :uri
        """,
    )
    suspend fun deleteLinkedRecord(
        uri: LinkedRecordUri,
    )
}

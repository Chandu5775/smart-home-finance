package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.Family
import com.example.data.model.FamilyInvitation
import com.example.data.model.FamilyMembership
import com.example.data.model.FamilyRole
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class FamilyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("User must be signed in with Google.")

    private fun requireUserId(): String = requireUser().uid

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserFamilies(uid: String): Flow<List<Family>> = flow {
        val path = "families"
        emitAll(
            db.collection("families")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Family::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFamilyMembers(familyId: String, uid: String): Flow<List<FamilyMembership>> = flow {
        val path = "families/$familyId/memberships"
        emitAll(
            db.collection("families").document(familyId)
                .collection("memberships")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(FamilyMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyInvitations(uid: String): Flow<List<FamilyInvitation>> = flow {
        val path = "familyInvitations"
        emitAll(
            db.collection("familyInvitations")
                .whereEqualTo("createdByUid", uid)
                .snapshots()
                .map { snap -> snap.toObjects(FamilyInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uid"
        return try {
            val user = requireUser()
            val ref = db.collection("users").document(user.uid)
            val existing = ref.get().await()
            if (existing.exists()) {
                val parsed = existing.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (parsed != null) return Result.success(parsed)
            }
            val displayName = user.displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "Family Member"
            val email = user.email?.takeIf { it.isNotBlank() }?.take(150) ?: "${user.uid}@google.user"
            val payload = mapOf(
                "userId" to user.uid,
                "displayName" to displayName,
                "email" to email,
                "photoUrl" to user.photoUrl?.toString()?.take(500),
                "preferredCurrency" to "INR",
                "themeMode" to "SYSTEM",
                "notificationsEnabled" to true,
                "billRemindersEnabled" to true,
                "budgetAlertsEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            val created = ref.get().await().toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(userId = user.uid, displayName = displayName, email = email)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        displayName: String,
        preferredCurrency: String,
        themeMode: String,
        notificationsEnabled: Boolean,
        billRemindersEnabled: Boolean,
        budgetAlertsEnabled: Boolean,
        photoUrl: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uid"
        return try {
            val userId = requireUserId()
            ensureUserProfile().getOrThrow()
            val safeName = displayName.trim().ifBlank { "Family Member" }.take(80)
            val updates = mutableMapOf<String, Any>(
                "displayName" to safeName,
                "preferredCurrency" to preferredCurrency.uppercase(),
                "themeMode" to themeMode,
                "notificationsEnabled" to notificationsEnabled,
                "billRemindersEnabled" to billRemindersEnabled,
                "budgetAlertsEnabled" to budgetAlertsEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!photoUrl.isNullOrBlank()) {
                updates["photoUrl"] = photoUrl.take(500)
            }
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setActiveFamily(familyId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        return try {
            val userId = requireUserId()
            ensureUserProfile().getOrThrow()
            db.collection("users").document(userId).update(
                mapOf(
                    "activeFamilyId" to familyId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun createFamily(
        familyName: String,
        baseCurrency: String,
        monthlyBudgetLimitMinor: Long
    ): Result<String> {
        var path = "families"
        return try {
            val user = requireUser()
            ensureUserProfile().getOrThrow()
            val safeName = familyName.trim().take(80)
            require(safeName.isNotEmpty()) { "Family name cannot be empty." }
            val familyRef = db.collection("families").document()
            path = familyRef.path
            val memberRef = familyRef.collection("memberships").document(user.uid)
            val userRef = db.collection("users").document(user.uid)
            val displayName = user.displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "Family Owner"
            val email = user.email?.takeIf { it.isNotBlank() }?.take(150) ?: "${user.uid}@google.user"

            val batch = db.batch()
            batch.set(
                familyRef,
                mapOf(
                    "name" to safeName,
                    "ownerId" to user.uid,
                    "baseCurrency" to baseCurrency.uppercase(),
                    "memberUids" to listOf(user.uid),
                    "monthlyBudgetLimitMinor" to monthlyBudgetLimitMinor.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                memberRef,
                mapOf(
                    "userId" to user.uid,
                    "familyId" to familyRef.id,
                    "displayName" to displayName,
                    "email" to email,
                    "role" to FamilyRole.OWNER.name,
                    "memberUids" to listOf(user.uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "activeFamilyId" to familyRef.id,
                    "preferredCurrency" to baseCurrency.uppercase(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(familyRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createInvitation(
        familyId: String,
        familyName: String,
        assignedRole: FamilyRole
    ): Result<String> {
        val code = generateInviteCode()
        val path = "familyInvitations/$code"
        return try {
            val uid = requireUserId()
            val safeRole = if (assignedRole == FamilyRole.OWNER) FamilyRole.ADMIN else assignedRole
            db.collection("familyInvitations").document(code).set(
                mapOf(
                    "familyId" to familyId,
                    "familyName" to familyName.take(80),
                    "createdByUid" to uid,
                    "assignedRole" to safeRole.name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinFamilyWithCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase()
        var path = "familyInvitations/$code"
        return try {
            val user = requireUser()
            ensureUserProfile().getOrThrow()
            require(code.matches(Regex("^[A-Za-z0-9_\\-]{4,32}$"))) { "Invalid invitation code format." }

            val inviteSnap = db.collection("familyInvitations").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invitation code not found."))
            }
            val invite = inviteSnap.toObject(FamilyInvitation::class.java)
                ?: return Result.failure(IllegalArgumentException("Invalid invitation record."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("This invitation code has been deactivated."))
            }

            val familyRef = db.collection("families").document(invite.familyId)
            path = familyRef.path
            val familySnap = familyRef.get().await()
            val family = familySnap.toObject(Family::class.java)
                ?: return Result.failure(IllegalStateException("Family workspace no longer exists."))

            if (user.uid in family.memberUids) {
                setActiveFamily(family.id)
                return Result.success(family.id)
            }

            val updatedMembers = (family.memberUids + user.uid).distinct()
            val displayName = user.displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "Member"
            val email = user.email?.takeIf { it.isNotBlank() }?.take(150) ?: "${user.uid}@google.user"

            val batch = db.batch()
            val memberRef = familyRef.collection("memberships").document(user.uid)
            batch.set(
                memberRef,
                mapOf(
                    "userId" to user.uid,
                    "familyId" to family.id,
                    "displayName" to displayName,
                    "email" to email,
                    "role" to invite.assignedRole,
                    "inviteCode" to code,
                    "memberUids" to updatedMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                familyRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(user.uid),
                mapOf(
                    "activeFamilyId" to family.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            // Sync denormalized memberUids onto existing family subcollection docs so queries see them
            syncMemberUidsAcrossCollections(family.id, updatedMembers)
            Result.success(family.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        familyId: String,
        targetUid: String,
        newRole: FamilyRole
    ): Result<Unit> {
        val path = "families/$familyId/memberships/$targetUid"
        return try {
            requireUserId()
            require(newRole != FamilyRole.OWNER) { "Cannot assign OWNER role to another member." }
            db.collection("families").document(familyId)
                .collection("memberships").document(targetUid)
                .update(
                    mapOf(
                        "role" to newRole.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMember(familyId: String, targetUid: String): Result<Unit> {
        val path = "families/$familyId/memberships/$targetUid"
        return try {
            requireUserId()
            val familyRef = db.collection("families").document(familyId)
            val family = familyRef.get().await().toObject(Family::class.java)
                ?: return Result.failure(IllegalStateException("Family not found"))
            if (targetUid == family.ownerId) {
                return Result.failure(IllegalArgumentException("Family Owner cannot be removed."))
            }
            val updatedMembers = family.memberUids.filter { it != targetUid }
            val batch = db.batch()
            batch.delete(familyRef.collection("memberships").document(targetUid))
            batch.update(
                familyRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            syncMemberUidsAcrossCollections(familyId, updatedMembers)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFamilySettings(
        familyId: String,
        name: String,
        baseCurrency: String,
        monthlyBudgetLimitMinor: Long
    ): Result<Unit> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            db.collection("families").document(familyId).update(
                mapOf(
                    "name" to name.trim().take(80),
                    "baseCurrency" to baseCurrency.uppercase(),
                    "monthlyBudgetLimitMinor" to monthlyBudgetLimitMinor.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun syncMemberUidsAcrossCollections(familyId: String, updatedMembers: List<String>) = coroutineScope {
        val subcollections = listOf(
            "memberships", "incomes", "expenses", "budgets", "loans", "emiPayments",
            "creditCards", "creditCardPayments", "savingsGoals", "bills", "investments",
            "stockTransactions", "watchlists", "exchangeRates", "notifications"
        )
        val familyRef = db.collection("families").document(familyId)
        subcollections.map { sub ->
            async {
                try {
                    val snap = familyRef.collection(sub).get().await()
                    if (!snap.isEmpty) {
                        val batch = db.batch()
                        var count = 0
                        for (doc in snap.documents) {
                            batch.update(
                                doc.reference,
                                mapOf(
                                    "memberUids" to updatedMembers,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            count++
                            if (count >= 400) break
                        }
                        batch.commit().await()
                    }
                } catch (_: Exception) {
                    // Best-effort sync for subcollections
                }
            }
        }.awaitAll()
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return buildString(8) {
            repeat(8) { append(chars[random.nextInt(chars.length)]) }
        }
    }
}

package dev.lacruzjs.sobreio.fake

import dev.lacruzjs.sobreio.data.repository.MemberRepository
import dev.lacruzjs.sobreio.domain.model.GroupRole
import dev.lacruzjs.sobreio.domain.model.Member
import kotlinx.coroutines.CompletableDeferred

class FakeMemberRepository(var members: List<Member> = emptyList()) : MemberRepository {

    val calls = mutableListOf<String>()

    var result: Result<List<Member>>? = null
    var changeRoleResult: Result<Unit> = Result.success(Unit)
    var removeResult: Result<Unit> = Result.success(Unit)

    /** When set, a read takes its rows at once and answers once released; a removal waits for [removeGate]. */
    var readGate: CompletableDeferred<Unit>? = null
    var removeGate: CompletableDeferred<Unit>? = null

    override suspend fun getMembers(groupId: String): Result<List<Member>> {
        val answer = result ?: Result.success(members)
        readGate?.await()
        return answer
    }

    override suspend fun changeRole(groupId: String, userId: String, role: GroupRole): Result<Unit> {
        calls += "changeRole($groupId, $userId, $role)"
        return changeRoleResult
    }

    override suspend fun removeMember(groupId: String, userId: String): Result<Unit> {
        calls += "removeMember($groupId, $userId)"
        removeGate?.await()
        return removeResult.onSuccess { members = members.filter { it.userId != userId } }
    }
}

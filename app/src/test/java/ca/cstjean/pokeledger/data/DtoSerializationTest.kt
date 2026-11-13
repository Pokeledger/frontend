package ca.cstjean.pokeledger.data

import ca.cstjean.pokeledger.data.auth.remote.AccountDto
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.auth.remote.ApiFieldErrorDto
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.LoginResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RefreshResponseDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.auth.remote.SessionUserDto
import ca.cstjean.pokeledger.data.binders.remote.AddBinderItemDto
import ca.cstjean.pokeledger.data.binders.remote.BinderDto
import ca.cstjean.pokeledger.data.binders.remote.BinderEntryDto
import ca.cstjean.pokeledger.data.binders.remote.BinderListDto
import ca.cstjean.pokeledger.data.binders.remote.BinderNameRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderSummaryDto
import ca.cstjean.pokeledger.data.binders.remote.CreateBinderDto
import ca.cstjean.pokeledger.data.binders.remote.DeletedBinderDto
import ca.cstjean.pokeledger.data.binders.remote.LineageCoverageDto
import ca.cstjean.pokeledger.data.binders.remote.RemovedEntryDto
import ca.cstjean.pokeledger.data.binders.remote.UpdateBinderDto
import ca.cstjean.pokeledger.data.catalog.remote.CardCriteriaDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetListDto
import ca.cstjean.pokeledger.data.catalog.remote.CardVerificationDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.VerificationVerdictDto
import ca.cstjean.pokeledger.data.common.mock.MockAccount
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.MockUserData
import ca.cstjean.pokeledger.data.common.mock.StoredBinder
import ca.cstjean.pokeledger.data.common.mock.StoredBinderEntry
import ca.cstjean.pokeledger.data.common.mock.StoredGoal
import ca.cstjean.pokeledger.data.common.mock.StoredPossession
import ca.cstjean.pokeledger.data.goals.remote.DeletedGoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalDto
import ca.cstjean.pokeledger.data.goals.remote.GoalListDto
import ca.cstjean.pokeledger.data.goals.remote.GoalProgressDto
import ca.cstjean.pokeledger.data.goals.remote.GoalSummaryDto
import ca.cstjean.pokeledger.data.goals.remote.GoalTargetDto
import ca.cstjean.pokeledger.data.goals.remote.GoalUpdateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.MissingCardDto
import ca.cstjean.pokeledger.data.goals.remote.MissingCardListDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.LocalItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionPageDto
import ca.cstjean.pokeledger.data.inventory.remote.RemovedItemDto
import ca.cstjean.pokeledger.data.inventory.remote.SetShelfDto
import ca.cstjean.pokeledger.data.inventory.remote.SetShelfPageDto
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

/**
 * Every JSON shape of the contracts (and of the simulated server's saved state) is read and written in each way
 * the wire allows: every field present, only the required ones, each optional one alone, an optional one
 * explicitly null, and each required one missing (which must be refused). The values come from the
 * descriptor of each class, so a new field is covered without touching this test.
 */
class DtoSerializationTest {
    private val lenient = Json { ignoreUnknownKeys = true }
    private val withDefaults = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val explicitNulls = Json { explicitNulls = true }

    private fun value(descriptor: SerialDescriptor): JsonElement = when (descriptor.kind) {
        PrimitiveKind.STRING -> JsonPrimitive("x")

        PrimitiveKind.BOOLEAN -> JsonPrimitive(true)

        PrimitiveKind.DOUBLE, PrimitiveKind.FLOAT -> JsonPrimitive(1.5)

        PrimitiveKind.INT, PrimitiveKind.LONG, PrimitiveKind.SHORT, PrimitiveKind.BYTE ->
            JsonPrimitive(1)

        StructureKind.LIST -> JsonArray(listOf(value(descriptor.getElementDescriptor(0))))

        StructureKind.MAP ->
            JsonObject(mapOf("k" to value(descriptor.getElementDescriptor(1))))

        else -> JsonObject(
            (0 until descriptor.elementsCount).associate {
                descriptor.getElementName(it) to value(descriptor.getElementDescriptor(it))
            }
        )
    }

    /** An object with the elements chosen by [keep]; [nulls] makes the optional nullable ones explicit nulls. */
    private fun obj(
        descriptor: SerialDescriptor,
        nulls: Boolean = false,
        keep: (Int) -> Boolean
    ): JsonObject = JsonObject(
        (0 until descriptor.elementsCount).filter(keep).associate { index ->
            val element = descriptor.getElementDescriptor(index)
            descriptor.getElementName(index) to
                if (nulls && element.isNullable) JsonNull else value(element)
        }
    )

    private fun <T> check(serializer: KSerializer<T>) {
        val d = serializer.descriptor
        val required = (0 until d.elementsCount).filterNot { d.isElementOptional(it) }
        val optional = (0 until d.elementsCount).filter { d.isElementOptional(it) }
        val shapes = buildList {
            add(obj(d) { true })
            add(obj(d) { it in required })
            add(obj(d, nulls = true) { true })
            add(obj(d, nulls = true) { it in required })
            optional.forEach { alone -> add(obj(d) { it in required || it == alone }) }
        }
        shapes.forEach { shape ->
            val decoded = lenient.decodeFromJsonElement(serializer, shape)
            listOf(lenient, withDefaults, explicitNulls).forEach { json ->
                val text = json.encodeToString(serializer, decoded)
                assertEquals(decoded, json.decodeFromString(serializer, text))
            }
            assertEquals(
                decoded,
                withDefaults.decodeFromJsonElement(
                    serializer,
                    withDefaults.encodeToJsonElement(serializer, decoded)
                )
            )
        }
        required.forEach { missing ->
            try {
                lenient.decodeFromJsonElement(serializer, obj(d) { it != missing })
                fail("${d.serialName}: '${d.getElementName(missing)}' is required")
            } catch (_: SerializationException) {
                // A required field that is absent is refused, never defaulted.
            }
        }
        // A reader that streams the text reaches the same values as the one that reads a tree.
        shapes.forEach {
            val text = it.toString()
            assertEquals(
                lenient.decodeFromJsonElement(serializer, it),
                lenient.decodeFromString(serializer, text)
            )
        }
    }

    @Test
    fun theAuthShapes() {
        check(RegisterRequestDto.serializer())
        check(AccountDto.serializer())
        check(LoginRequestDto.serializer())
        check(SessionUserDto.serializer())
        check(LoginResponseDto.serializer())
        check(RefreshResponseDto.serializer())
        check(ApiErrorDto.serializer())
        check(ApiFieldErrorDto.serializer())
    }

    @Test
    fun theCatalogShapes() {
        check(CatalogCardDto.serializer())
        check(CatalogPageDto.serializer())
        check(CardSetDto.serializer())
        check(CardSetListDto.serializer())
        check(CardCriteriaDto.serializer())
        check(CardVerificationDto.serializer())
        check(VerificationVerdictDto.serializer())
    }

    @Test
    fun theInventoryShapes() {
        check(AddItemRequestDto.serializer())
        check(ChangeFinishRequestDto.serializer())
        check(RemovedItemDto.serializer())
        check(LocalItemRequestDto.serializer())
        check(PossessionDto.serializer())
        check(PossessionPageDto.serializer())
        check(SetShelfDto.serializer())
        check(SetShelfPageDto.serializer())
    }

    @Test
    fun theGoalsShapes() {
        check(TargetRequestDto.serializer())
        check(GoalCreateRequestDto.serializer())
        check(GoalUpdateRequestDto.serializer())
        check(GoalTargetDto.serializer())
        check(GoalProgressDto.serializer())
        check(GoalDto.serializer())
        check(GoalSummaryDto.serializer())
        check(GoalListDto.serializer())
        check(MissingCardDto.serializer())
        check(MissingCardListDto.serializer())
        check(DeletedGoalDto.serializer())
    }

    @Test
    fun theBindersShapes() {
        check(BinderSummaryDto.serializer())
        check(BinderListDto.serializer())
        check(BinderNameRequestDto.serializer())
        check(BinderEntryDto.serializer())
        check(LineageCoverageDto.serializer())
        check(BinderDto.serializer())
        check(CreateBinderDto.serializer())
        check(UpdateBinderDto.serializer())
        check(AddBinderItemDto.serializer())
        check(BinderOrderRequestDto.serializer())
        check(DeletedBinderDto.serializer())
        check(RemovedEntryDto.serializer())
    }

    @Test
    fun theSimulatedServersSavedState() {
        check(MockAccount.serializer())
        check(StoredPossession.serializer())
        check(StoredGoal.serializer())
        check(StoredBinderEntry.serializer())
        check(StoredBinder.serializer())
        check(MockUserData.serializer())
        check(MockState.serializer())
    }
}

package dev.lacruzjs.sobreio.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * Tells Navigation 3 how to save the back stack on platforms without reflection (iOS). Every [NavKey] of
 * Routes.kt must be registered here, or the back stack cannot be restored.
 */
internal val NavSavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(SignIn::class)
            subclass(SignUp::class)
            subclass(ConfirmEmail::class)
            subclass(PasswordRecovery::class)
            subclass(Groups::class)
            subclass(Group::class)
            subclass(GroupSettings::class)
            subclass(Tags::class)
            subclass(GroupReview::class)
            subclass(GroupProjection::class)
            subclass(AccountsTotal::class)
            subclass(MovementsReport::class)
            subclass(DefaultDetail::class)
            subclass(GroupForm::class)
            subclass(AccountDetail::class)
            subclass(AccountMovements::class)
            subclass(AccountForm::class)
            subclass(BankImport::class)
            subclass(EnvelopeForm::class)
            subclass(EnvelopeDetail::class)
            subclass(EnvelopeMovements::class)
            subclass(TagMovements::class)
            subclass(EnvelopeTransfersOf::class)
            subclass(EnvelopeTransferForm::class)
            subclass(MovementForm::class)
            subclass(MovementDetail::class)
            subclass(MovementDetailOver::class)
            subclass(CommitmentForm::class)
            subclass(CommitmentDetail::class)
            subclass(TimeZonePicker::class)
            subclass(Profile::class)
            subclass(DeleteAccount::class)
        }
    }
}

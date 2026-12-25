package de.amon.trainsammler.domain.spotting

sealed class SpottingError(override val message: String) : Exception(message) {
    data object AlreadyIdentified :
        SpottingError("Diese Sichtung ist bereits eindeutig einer Baureihe zugeordnet.")

    data object CannotAssignLegacyEntry :
        SpottingError("Eine Sichtung kann nicht einem Altbestand-Platzhalter zugeordnet werden.")

    data object SpottingDoesNotBelongToTrain :
        SpottingError("Diese Sichtung gehört nicht zu der gewählten Baureihe.")

    data object SpottingHasNoPhoto :
        SpottingError("Nur Sichtungen mit eigenem Foto können als Titelbild festgelegt werden.")

    data class SpottingNotFound(val spottingId: String) :
        SpottingError("Sichtung nicht gefunden: $spottingId")

    data class TrainNotFound(val catalogId: String) :
        SpottingError("Baureihe nicht gefunden: $catalogId")
}

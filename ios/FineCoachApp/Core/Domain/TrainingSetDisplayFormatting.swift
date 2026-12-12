import Foundation

/// The raw fields needed to render one recorded Set as a human-readable
/// string. Exists so `TrainingSet.displaySummary` (in-progress/History UI)
/// and `ShareReportPolicy.setLine` (Share Report) -- two different types
/// with overlapping but non-identical field sets -- can share exactly one
/// formatting implementation instead of drifting into independent copies.
public protocol TrainingSetDisplayValues {
    var recordMode: RecordMode { get }
    var weightValue: DecimalValue? { get }
    var repetitionCount: DecimalValue? { get }
    var durationSeconds: DecimalValue? { get }
    var side: SetSide { get }
    var leftValue: DecimalValue? { get }
    var rightValue: DecimalValue? { get }
    var distanceValue: DecimalValue? { get }
    var speedValue: DecimalValue? { get }
    var resistanceValue: DecimalValue? { get }
}

/// Single source of truth for rendering one Set's recorded values as a
/// human-readable string. `.duration` and `.cardio` both show
/// `durationSeconds` via `DurationTextParser.formatForEditing` (e.g.
/// "5分30秒") -- gym cardio never runs past an hour, so minutes+seconds is
/// precise enough and matches the same text format the coach types in.
/// Storage itself always stays in seconds.
public enum TrainingSetDisplayFormatting {
    /// - Parameter weightUnit: the unit label printed after weights. Defaults to "kg", what every
    ///   Coach-side caller shows; the archive viewer passes "lb" when the local display setting
    ///   asks for it (the values are converted by the caller, not here).
    /// A number and its unit per design-system README §13: one space before
    /// the unit (N1/N3), except "%" which follows the number directly (N2).
    public static func quantity(_ number: String, unit: String) -> String {
        unit == "%" ? "\(number)%" : "\(number) \(unit)"
    }

    public static func repetitions(_ number: String, locale: Locale = .current) -> String {
        if let count = Int64(number) {
            return LocalizedFormatting.format("format.set.reps", locale: locale, count)
        }
        // Preserve canonical precision for legacy values outside the integer formatter range.
        return LocalizedFormatting.format("format.set.repsFallback", locale: locale, number)
    }

    public static func summary(
        for values: TrainingSetDisplayValues, weightUnit: String = "kg", locale: Locale = .current
    ) -> String {
        switch values.recordMode {
        case .weightReps:
            let repsText = values.repetitionCount?.canonicalString ?? "-"
            switch values.side {
            case .none:
                return "\(values.weightValue?.canonicalString ?? "-") \(weightUnit) × \(repsText)"
            case .left:
                return
                    LocalizedFormatting.format(
                        "format.set.left", locale: locale,
                        (values.leftValue ?? values.weightValue)?.canonicalString ?? "-", weightUnit, repsText)
            case .right:
                return
                    LocalizedFormatting.format(
                        "format.set.right", locale: locale,
                        (values.rightValue ?? values.weightValue)?.canonicalString ?? "-", weightUnit, repsText)
            case .bilateral:
                if let leftValue = values.leftValue, let rightValue = values.rightValue,
                    leftValue.canonicalString == rightValue.canonicalString
                {
                    // 「每侧重量」 entry (P0-D8) records the same value on both sides.
                    return LocalizedFormatting.format(
                        "format.set.eachSide", locale: locale, leftValue.canonicalString, weightUnit, repsText)
                }
                if let leftValue = values.leftValue, let rightValue = values.rightValue {
                    return
                        LocalizedFormatting.format(
                            "format.set.splitSides", locale: locale, leftValue.canonicalString, weightUnit,
                            rightValue.canonicalString, weightUnit, repsText)
                }
                return LocalizedFormatting.format(
                    "format.set.bilateral", locale: locale, values.weightValue?.canonicalString ?? "-", weightUnit,
                    repsText)
            }
        case .reps:
            return repetitions(values.repetitionCount?.canonicalString ?? "-", locale: locale)
        case .duration:
            guard let durationSeconds = values.durationSeconds else { return "-" }
            return DurationTextParser.formatForEditing(secondsText: durationSeconds.canonicalString, locale: locale)
        case .cardio:
            var parts: [String] = []
            parts.append(
                values.durationSeconds.map {
                    DurationTextParser.formatForEditing(secondsText: $0.canonicalString, locale: locale)
                }
                    ?? "-"
            )
            parts.append("\(values.distanceValue?.canonicalString ?? "-") km")
            if let speedValue = values.speedValue {
                parts.append(LocalizedFormatting.format("format.set.speed", locale: locale, speedValue.canonicalString))
            }
            if let resistanceValue = values.resistanceValue {
                parts.append(
                    LocalizedFormatting.format("format.set.level", locale: locale, resistanceValue.canonicalString))
            }
            return parts.joined(separator: " · ")
        }
    }
}

extension TrainingSet: TrainingSetDisplayValues {}

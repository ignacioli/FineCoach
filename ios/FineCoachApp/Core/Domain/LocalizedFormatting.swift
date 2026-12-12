import Foundation

/// Resolves presentation copy using an explicit locale without changing stored values.
enum LocalizedFormatting {
    static func isChinese(_ locale: Locale) -> Bool {
        locale.language.languageCode?.identifier == "zh"
    }

    static func text(_ key: String, locale: Locale) -> String {
        let language = isChinese(locale) ? "zh-Hans" : "en"
        let bundle = Bundle.main.path(forResource: language, ofType: "lproj").flatMap(Bundle.init(path:)) ?? .main
        return String(localized: String.LocalizationValue(key), bundle: bundle, locale: locale)
    }

    static func format(_ key: String, locale: Locale, _ arguments: CVarArg...) -> String {
        String(format: text(key, locale: locale), locale: locale, arguments: arguments)
    }
}

/// Date-only values use a Gregorian calendar; instants retain the caller's time zone.
public enum DateTextFormatting {
    public enum Style: String, Sendable {
        case monthDay
        case fullDate
        case monthYear
        case weekday
        case weekdayNarrow
        case timestamp
        case reportDay
    }

    public static func string(
        from date: Date, style: Style, locale: Locale = .current, calendar: Calendar = Calendar(identifier: .gregorian)
    ) -> String {
        let formatter = DateFormatter()
        formatter.locale = locale
        formatter.calendar = calendar
        formatter.timeZone = calendar.timeZone
        if LocalizedFormatting.isChinese(locale) {
            // Localized patterns preserve the approved Chinese spacing and weekday forms.
            formatter.dateFormat = LocalizedFormatting.text("format.date.pattern." + style.rawValue, locale: locale)
        } else {
            let template: String
            switch style {
            case .monthDay: template = "MMMd"
            case .fullDate, .reportDay: template = "yMMMd"
            case .monthYear: template = "yMMMM"
            case .weekday: template = "EEE"
            case .weekdayNarrow: template = "EEE"
            case .timestamp: template = "yMMMdHHmm"
            }
            formatter.setLocalizedDateFormatFromTemplate(template)
        }
        return formatter.string(from: date)
    }

    public static func string(from date: LocalDate, style: Style, locale: Locale = .current) -> String {
        let calendar = Calendar(identifier: .gregorian)
        return string(from: date.startOfDay(calendar: calendar), style: style, locale: locale, calendar: calendar)
    }

    public static func dayWithWeekday(
        _ date: Date, chineseSeparator: String = " · ", locale: Locale = .current,
        calendar: Calendar = Calendar(identifier: .gregorian)
    ) -> String {
        string(from: date, style: .monthDay, locale: locale, calendar: calendar)
            + (LocalizedFormatting.isChinese(locale) ? chineseSeparator : " · ")
            + string(from: date, style: .weekday, locale: locale, calendar: calendar)
    }

    public static func dayWithWeekday(
        _ date: LocalDate, chineseSeparator: String = " · ", locale: Locale = .current
    ) -> String {
        let calendar = Calendar(identifier: .gregorian)
        return dayWithWeekday(
            date.startOfDay(calendar: calendar), chineseSeparator: chineseSeparator, locale: locale, calendar: calendar)
    }
}

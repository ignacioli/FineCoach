import SwiftUI
import UIKit

@MainActor
final class CalendarViewModel: ObservableObject {
    @Published var displayedMonthStart: LocalDate
    @Published var selectedDate: LocalDate
    @Published var appointmentsByDate: [LocalDate: [Appointment]] = [:]
    @Published var studentNames: [StableUUID: String] = [:]
    @Published var errorMessage: String?

    private let appointmentUseCases: AppointmentUseCases
    private let studentUseCases: StudentUseCases
    private let calendar: Calendar

    let courseActions: CourseActions

    init(
        appointmentUseCases: AppointmentUseCases,
        studentUseCases: StudentUseCases,
        creditLedgerUseCases: CreditLedgerUseCases? = nil,
        calendar: Calendar
    ) {
        self.appointmentUseCases = appointmentUseCases
        self.studentUseCases = studentUseCases
        self.calendar = calendar
        self.courseActions = CourseActions(
            appointmentUseCases: appointmentUseCases,
            creditLedgerUseCases: creditLedgerUseCases
        )
        let today = appointmentUseCases.todayLocalDate()
        self.displayedMonthStart = (try? LocalDate(year: today.year, month: today.month, day: 1)) ?? today
        self.selectedDate = today
    }

    var selectedDateAppointments: [Appointment] {
        (appointmentsByDate[selectedDate] ?? []).sorted { $0.startTime < $1.startTime }
    }

    /// Days in the displayed month, MUST NOT exceed the month's real length
    /// (no Feb 30th) -- computed via the injected Calendar (T007a), never a
    /// hardcoded 28/30/31 table.
    var daysInDisplayedMonth: Int {
        let start = displayedMonthStart.startOfDay(calendar: calendar)
        return calendar.range(of: .day, in: .month, for: start)?.count ?? 30
    }

    /// Leading blank cells so day 1 lands under the correct Sunday-first
    /// column (data-model has no first-weekday preference; matches the G5
    /// hi-fi mockup's 日一二三四五六 header).
    var leadingBlankCount: Int {
        Int(displayedMonthStart.weekday(calendar: calendar).rawValue % 7)
    }

    func goToPreviousMonth() {
        shiftMonth(by: -1)
    }

    func goToNextMonth() {
        shiftMonth(by: 1)
    }

    private func shiftMonth(by delta: Int) {
        var year = displayedMonthStart.year
        var month = displayedMonthStart.month + delta
        while month < 1 {
            month += 12
            year -= 1
        }
        while month > 12 {
            month -= 12
            year += 1
        }
        displayedMonthStart = (try? LocalDate(year: year, month: month, day: 1)) ?? displayedMonthStart
    }

    func selectDay(_ day: Int) {
        guard let date = try? LocalDate(year: displayedMonthStart.year, month: displayedMonthStart.month, day: day)
        else {
            return
        }
        selectedDate = date
    }

    func reload() async {
        do {
            let days = (1...daysInDisplayedMonth).compactMap { day in
                try? LocalDate(year: displayedMonthStart.year, month: displayedMonthStart.month, day: day)
            }
            let appointments = try await appointmentUseCases.appointments(onLocalDates: days)
            var byDate: [LocalDate: [Appointment]] = [:]
            for appointment in appointments {
                byDate[appointment.date, default: []].append(appointment)
            }
            appointmentsByDate = byDate

            var names = studentNames
            for appointment in appointments where names[appointment.studentID] == nil {
                if let student = try? await studentUseCases.student(id: appointment.studentID) {
                    names[appointment.studentID] = student.displayName.value
                }
            }
            studentNames = names
            errorMessage = nil
        } catch {
            errorMessage = String(localized: "today.error.generic")
        }
    }

    func displayName(for studentID: StableUUID) -> String {
        studentNames[studentID] ?? ""
    }

    func present(_ message: String) {
        errorMessage = message
    }
}

/// 03 月历 (T069e; `25-calendar-v2`): title and month switcher on one row,
/// Sunday-first grid of `FCCalendarDayCell` with has-appointment dots, the
/// selected day's rows (time · 学员 · 部位, status, ›) opening the same D1
/// course action sheet as 今日, and a pinned "＋ 添加课程安排" button.
struct CalendarView: View {
    @StateObject private var viewModel: CalendarViewModel
    @Binding var path: [RootDestination]
    @State private var sheetAppointment: Appointment?
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    private static var weekdaySymbols: [String] {
        CalendarDatePresentation.weekdaySymbols()
    }

    init(
        appointmentUseCases: AppointmentUseCases,
        studentUseCases: StudentUseCases,
        creditLedgerUseCases: CreditLedgerUseCases? = nil,
        calendar: Calendar,
        path: Binding<[RootDestination]>
    ) {
        _viewModel = StateObject(
            wrappedValue: CalendarViewModel(
                appointmentUseCases: appointmentUseCases,
                studentUseCases: studentUseCases,
                creditLedgerUseCases: creditLedgerUseCases,
                calendar: calendar
            )
        )
        _path = path
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: FCPrimitives.space4) {
                header
                weekdayHeaderRow
                monthGrid
                FCListRowDivider()
                selectedDaySection
            }
            .padding(.horizontal, FCPrimitives.space4)
            .padding(.bottom, FCPrimitives.space6)
        }
        .safeAreaInset(edge: .bottom) {
            FCButton(title: String(localized: "calendar.addAppointment")) {
                path.append(.appointmentEditor(.create(studentID: nil, date: viewModel.selectedDate)))
            }
            .accessibilityIdentifier(FCAccessibilityID.calendarAdd)
            .padding(.horizontal, FCPrimitives.space4)
            .padding(.vertical, FCPrimitives.space2)
            .background(FCSemanticColors.surfacePage)
        }
        .background(FCSemanticColors.surfacePage)
        .fcSecondaryPage()
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(FCAccessibilityID.calendarRoot)
        .courseActionSheet(
            appointment: $sheetAppointment,
            path: $path,
            actions: viewModel.courseActions,
            studentName: { viewModel.displayName(for: $0) },
            onChanged: { await viewModel.reload() },
            onError: { viewModel.present($0) }
        )
        .task { await viewModel.reload() }
        .onChange(of: viewModel.displayedMonthStart) { _, _ in
            Task { await viewModel.reload() }
        }
        .onChange(of: path) { _, _ in
            Task { await viewModel.reload() }
        }
    }

    /// One row when the title keeps its natural width beside the month controls.
    /// A tighter width moves the month controls to a second row instead of
    /// squeezing the title down to a character wrap.
    private var header: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .center, spacing: 0) {
                FCPageHeader(title: String(localized: "calendar.title"), back: .init())
                    .fixedSize(horizontal: true, vertical: false)
                Spacer(minLength: FCPrimitives.space2)
                monthNavigation(allowsMonthWrap: false)
                    .fixedSize(horizontal: true, vertical: false)
            }
            VStack(alignment: .leading, spacing: FCPrimitives.space2) {
                FCPageHeader(title: String(localized: "calendar.title"), back: .init())
                monthNavigation(allowsMonthWrap: true)
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
    }

    /// The one-line candidate keeps the month on one line so its width is measured
    /// in full. The second row lets that text wrap inside the space beside the
    /// buttons; at the default size the month still fits on one line.
    private func monthNavigation(allowsMonthWrap: Bool) -> some View {
        HStack(alignment: .center, spacing: FCPrimitives.space2) {
            Text(CalendarDatePresentation.yearMonth(viewModel.displayedMonthStart))
                .fcFont(.headline)
                .foregroundStyle(FCSemanticColors.textPrimary)
                .multilineTextAlignment(allowsMonthWrap ? .trailing : .leading)
                .fixedSize(horizontal: !allowsMonthWrap, vertical: allowsMonthWrap)
                .frame(maxWidth: allowsMonthWrap ? .infinity : nil, alignment: .trailing)
            Button {
                viewModel.goToPreviousMonth()
            } label: {
                FCSymbol(.back)
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("calendar.previousMonth"))
            .accessibilityIdentifier(FCAccessibilityID.calendarPreviousMonth)
            Button {
                viewModel.goToNextMonth()
            } label: {
                FCSymbol(.forward)
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("calendar.nextMonth"))
            .accessibilityIdentifier(FCAccessibilityID.calendarNextMonth)
        }
    }

    private var weekdayHeaderRow: some View {
        HStack(spacing: 0) {
            ForEach(Self.weekdaySymbols, id: \.self) { symbol in
                Text(symbol)
                    .fcFont(.sectionLabel)
                    .foregroundStyle(FCSemanticColors.textSecondary)
                    .frame(maxWidth: .infinity)
            }
        }
        .accessibilityHidden(true)
    }

    private var monthGrid: some View {
        let columns = Array(repeating: GridItem(.flexible(), spacing: 0), count: 7)
        return LazyVGrid(columns: columns, spacing: FCPrimitives.space2) {
            ForEach(-viewModel.leadingBlankCount..<0, id: \.self) { _ in
                Color.clear.frame(height: 44)
            }
            ForEach(1...viewModel.daysInDisplayedMonth, id: \.self) { day in
                dayCell(day)
            }
        }
    }

    private func dayCell(_ day: Int) -> some View {
        let date = try? LocalDate(
            year: viewModel.displayedMonthStart.year, month: viewModel.displayedMonthStart.month, day: day)
        let hasAppointments = date.map { !(viewModel.appointmentsByDate[$0] ?? []).isEmpty } ?? false
        return FCCalendarDayCell(
            day: day,
            isSelected: date == viewModel.selectedDate,
            hasAppointments: hasAppointments
        ) {
            viewModel.selectDay(day)
        }
        .accessibilityIdentifier(FCAccessibilityID.calendarDay(day))
    }

    private var selectedDaySection: some View {
        VStack(alignment: .leading, spacing: FCPrimitives.space2) {
            Text(CalendarDatePresentation.selectedDayTitle(viewModel.selectedDate))
                .fcFont(.headline)
                .foregroundStyle(FCSemanticColors.textPrimary)

            if let errorMessage = viewModel.errorMessage {
                Text(errorMessage)
                    .fcFont(.caption)
                    .foregroundStyle(FCSemanticColors.statusDestructive)
            }

            if viewModel.selectedDateAppointments.isEmpty {
                VStack(spacing: FCPrimitives.space2) {
                    FCAmbientEmptyScene(side: 160)
                    Text(String(localized: "calendar.empty"))
                        .fcFont(.headline)
                        .foregroundStyle(FCSemanticColors.actionPrimary)
                }
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .accessibilityIdentifier(FCAccessibilityID.calendarEmptyState)
            } else {
                VStack(spacing: 0) {
                    ForEach(viewModel.selectedDateAppointments, id: \.id) { appointment in
                        appointmentRow(appointment)
                        FCListRowDivider()
                    }
                }
            }
        }
    }

    /// Whole row tappable for a scheduled appointment → D1 sheet (D5).
    private func appointmentRow(_ appointment: Appointment) -> some View {
        let isActionable = appointment.status == .scheduled
        return Button {
            if isActionable {
                sheetAppointment = appointment
            }
        } label: {
            ViewThatFits(in: .horizontal) {
                horizontalAppointment(appointment, isActionable: isActionable)
                stackedAppointment(appointment, isActionable: isActionable)
            }
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!isActionable)
        .accessibilityIdentifier(FCAccessibilityID.calendarAppointmentRow(appointment.id))
    }

    /// Horizontal only when the row can give the name about three body ems
    /// beside the time, status, and disclosure. A long name wraps in that slot.
    private func horizontalAppointment(_ appointment: Appointment, isActionable: Bool) -> some View {
        AppointmentRowClusterLayout(
            spacing: FCPrimitives.space3,
            minimumNameWidth: AppointmentRowClusterLayout.minimumNameWidth(dynamicTypeSize)
        ) {
            appointmentTime(appointment)
            appointmentName(appointment)
            appointmentStatus(appointment)
            if isActionable {
                FCSymbol(.forward)
            }
        }
    }

    /// Used only when time, status, and disclosure no longer fit on one line.
    /// Status and disclosure stay together on the last line.
    private func stackedAppointment(_ appointment: Appointment, isActionable: Bool) -> some View {
        VStack(alignment: .leading, spacing: FCPrimitives.space2) {
            appointmentTime(appointment)
            appointmentName(appointment)
                .frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: FCPrimitives.space3) {
                appointmentStatus(appointment)
                if isActionable {
                    FCSymbol(.forward)
                }
            }
        }
    }

    private func appointmentTime(_ appointment: Appointment) -> some View {
        Text(appointment.startTime.canonicalString)
            .fcFont(.callout, weight: .semibold)
            .foregroundStyle(FCSemanticColors.textPrimary)
            .fixedSize(horizontal: true, vertical: true)
    }

    private func appointmentName(_ appointment: Appointment) -> some View {
        Text(
            TodayRowPresentation.nameAndFocus(
                viewModel.displayName(for: appointment.studentID), appointment.trainingFocus)
        )
        .fcFont(.body)
        .foregroundStyle(FCSemanticColors.textPrimary)
        .fixedSize(horizontal: false, vertical: true)
    }

    private func appointmentStatus(_ appointment: Appointment) -> some View {
        Text(
            TodayRowStatusPresentation.title(
                for: TodayOrderedAppointment(appointment: appointment, section: .remainingToday))
        )
        .fcFont(.caption)
        .foregroundStyle(FCSemanticColors.textSecondary)
        .fixedSize(horizontal: true, vertical: true)
    }
}

/// Horizontal appointment row. Child 0 is the time, child 1 is the name, and
/// every later child (status, disclosure, or a status badge) stays on that line.
/// The row fits only when the proposal covers the fixed cluster plus a minimum
/// name slot. A proposal with no finite width uses that same slot, so the name
/// is not reported at zero width. The unwrapped name is not the fit width:
/// `ViewThatFits` would then drop a long name that should stay horizontal.
struct AppointmentRowClusterLayout: Layout {
    var spacing: CGFloat
    var minimumNameWidth: CGFloat

    /// About three body ems at `dynamicTypeSize`. The em is the scaled body
    /// point size, so the slot tracks Dynamic Type without a point-size literal.
    static func minimumNameWidth(_ dynamicTypeSize: DynamicTypeSize) -> CGFloat {
        let style = FCTextStyle.body
        let base = FCFont.uiFont(size: style.size, weight: style.weight)
        let traits = UITraitCollection(preferredContentSizeCategory: dynamicTypeSize.fcContentSizeCategory)
        let scaled = UIFontMetrics(forTextStyle: style.scalingBase)
            .scaledFont(for: base, compatibleWith: traits)
        let bodyEms: CGFloat = 3
        return scaled.pointSize * bodyEms
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard subviews.count >= 2 else { return fallbackSize(proposal, subviews) }
        let fixedWidth = trailingClusterWidth(subviews)
        let minimum = fixedWidth + minimumNameWidth
        let width = resolvedWidth(proposal, minimum: minimum, ideal: minimum)
        let nameWidth = max(minimumNameWidth, width - fixedWidth)
        let nameHeight = subviews[1].sizeThatFits(ProposedViewSize(width: nameWidth, height: nil)).height
        let height = max(nameHeight, fixedHeight(subviews))
        return CGSize(width: width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard subviews.count >= 2 else {
            placeFallback(in: bounds, subviews: subviews)
            return
        }
        let timeSize = subviews[0].sizeThatFits(.unspecified)
        let fixedWidth = trailingClusterWidth(subviews)
        let availableNameWidth = bounds.width - fixedWidth
        if availableNameWidth >= minimumNameWidth {
            let nameSize = subviews[1].sizeThatFits(ProposedViewSize(width: availableNameWidth, height: nil))
            place(subviews[0], size: timeSize, x: bounds.minX, in: bounds)
            subviews[1].place(
                at: CGPoint(x: bounds.minX + timeSize.width + spacing, y: bounds.midY - nameSize.height / 2),
                proposal: ProposedViewSize(width: availableNameWidth, height: nameSize.height)
            )
            var x = bounds.maxX
            for index in stride(from: subviews.count - 1, through: 2, by: -1) {
                let size = subviews[index].sizeThatFits(.unspecified)
                x -= size.width
                place(subviews[index], size: size, x: x, in: bounds)
                x -= spacing
            }
            return
        }
        // Narrower than the name slot: keep the minimum name width and place
        // the trailing cluster after it, so time and status do not overlap.
        let nameSize = subviews[1].sizeThatFits(ProposedViewSize(width: minimumNameWidth, height: nil))
        place(subviews[0], size: timeSize, x: bounds.minX, in: bounds)
        let nameX = bounds.minX + timeSize.width + spacing
        subviews[1].place(
            at: CGPoint(x: nameX, y: bounds.midY - nameSize.height / 2),
            proposal: ProposedViewSize(width: minimumNameWidth, height: nameSize.height)
        )
        var x = nameX + minimumNameWidth + spacing
        for index in 2..<subviews.count {
            let size = subviews[index].sizeThatFits(.unspecified)
            place(subviews[index], size: size, x: x, in: bounds)
            x += size.width + spacing
        }
    }

    /// A finite proposal narrower than `minimum` reports `minimum`, so
    /// `ViewThatFits` rejects this row. No finite width reports `ideal`
    /// (the fixed cluster plus the minimum name slot).
    private func resolvedWidth(_ proposal: ProposedViewSize, minimum: CGFloat, ideal: CGFloat) -> CGFloat {
        guard let proposed = proposal.width, proposed.isFinite else { return ideal }
        return proposed < minimum ? minimum : proposed
    }

    private func trailingClusterWidth(_ subviews: Subviews) -> CGFloat {
        var width = subviews[0].sizeThatFits(.unspecified).width
        for index in 2..<subviews.count {
            width += spacing + subviews[index].sizeThatFits(.unspecified).width
        }
        width += spacing
        return width
    }

    private func fixedHeight(_ subviews: Subviews) -> CGFloat {
        var height = subviews[0].sizeThatFits(.unspecified).height
        for index in 2..<subviews.count {
            height = max(height, subviews[index].sizeThatFits(.unspecified).height)
        }
        return height
    }

    private func place(_ subview: LayoutSubview, size: CGSize, x: CGFloat, in bounds: CGRect) {
        subview.place(
            at: CGPoint(x: x, y: bounds.midY - size.height / 2),
            proposal: ProposedViewSize(width: size.width, height: size.height)
        )
    }

    private func fallbackSize(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGSize {
        subviews.reduce(CGSize.zero) { partial, subview in
            let size = subview.sizeThatFits(proposal)
            return CGSize(width: partial.width + size.width, height: max(partial.height, size.height))
        }
    }

    private func placeFallback(in bounds: CGRect, subviews: Subviews) {
        var x = bounds.minX
        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            subview.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(size))
            x += size.width + spacing
        }
    }
}

enum CalendarDatePresentation {
    static func weekdaySymbols(locale: Locale = .current) -> [String] {
        let calendar = Calendar(identifier: .gregorian)
        let sunday = calendar.date(from: DateComponents(year: 1970, month: 1, day: 4, hour: 12))!
        return (0..<7).map {
            DateTextFormatting.string(
                from: sunday.addingTimeInterval(Double($0) * 86400), style: .weekdayNarrow, locale: locale,
                calendar: calendar)
        }
    }

    static func yearMonth(_ date: LocalDate, locale: Locale = .current) -> String {
        DateTextFormatting.string(from: date, style: .monthYear, locale: locale)
    }

    static func selectedDayTitle(_ date: LocalDate, locale: Locale = .current) -> String {
        DateTextFormatting.dayWithWeekday(date, locale: locale)
    }
}

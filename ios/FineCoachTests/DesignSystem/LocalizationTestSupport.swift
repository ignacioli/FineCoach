import Foundation

/// Shared catalog inspection and comment lexing for localization gates.
enum LocalizationTestSupport {
    static var iosRoot: URL {
        URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
    }

    enum InvalidCatalog: Error {
        case malformed(String)
    }

    static func catalog(_ name: String) throws -> [String: [String: Any]] {
        let url = iosRoot.appendingPathComponent("FineCoachApp/Resources/\(name).xcstrings")
        guard let root = try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any],
            let strings = root["strings"] as? [String: [String: Any]], !strings.isEmpty
        else { throw InvalidCatalog.malformed(name) }
        return strings
    }

    static func units(in node: [String: Any]) -> [[String: Any]] {
        var result: [[String: Any]] = []
        if let unit = node["stringUnit"] as? [String: Any] { result.append(unit) }
        for (key, value) in node where key != "stringUnit" {
            if let child = value as? [String: Any] { result += units(in: child) }
        }
        return result
    }

    static func expandedValues(_ node: [String: Any]) throws -> [String] {
        if let variations = node["variations"] as? [String: Any] {
            guard let plural = variations["plural"] as? [String: [String: Any]], !plural.isEmpty else {
                throw InvalidCatalog.malformed("empty or unsupported variation")
            }
            return try plural.sorted(by: { $0.key < $1.key }).flatMap { try expandedValues($0.value) }
        }
        guard let unit = node["stringUnit"] as? [String: Any], let value = unit["value"] as? String else {
            throw InvalidCatalog.malformed("missing stringUnit")
        }
        var values = [value]
        if let substitutions = node["substitutions"] as? [String: [String: Any]] {
            for (name, substitution) in substitutions.sorted(by: { $0.key < $1.key }) {
                guard let argument = substitution["argNum"] as? Int, argument > 0,
                    let specifier = substitution["formatSpecifier"] as? String, !specifier.isEmpty
                else { throw InvalidCatalog.malformed("invalid substitution \(name)") }
                let marker = "%#@\(name)@"
                guard values.allSatisfy({ $0.contains(marker) }) else {
                    throw InvalidCatalog.malformed("unused substitution \(name)")
                }
                let branches = try expandedValues(substitution)
                guard branches.allSatisfy({ signature($0).contains("\(argument):\(specifier)") }) else {
                    throw InvalidCatalog.malformed("substitution argument/type mismatch: \(name)")
                }
                values = values.flatMap { value in branches.map { value.replacingOccurrences(of: marker, with: $0) } }
            }
        }
        guard values.allSatisfy({ !$0.contains("%#@") }) else {
            throw InvalidCatalog.malformed("unresolved substitution")
        }
        return values
    }

    static func signature(_ text: String) -> [String] {
        let text = text.replacingOccurrences(of: "%%", with: "")
        let pattern = #"%(?:(\d+)\$)?[-+0 #]*\d*(?:\.\d+)?(lld|ld|d|@|f|g)"#
        let regex = try! NSRegularExpression(pattern: pattern)
        let source = text as NSString
        var nextArgument = 1
        var result: [String] = []
        for match in regex.matches(in: text, range: NSRange(location: 0, length: source.length)) {
            let index: Int
            if match.range(at: 1).location != NSNotFound {
                index = Int(source.substring(with: match.range(at: 1)))!
            } else {
                index = nextArgument
                nextArgument += 1
            }
            result.append("\(index):\(source.substring(with: match.range(at: 2)))")
        }
        let variables = try! NSRegularExpression(pattern: #"\$\{[^}]+\}"#)
        result += variables.matches(in: text, range: NSRange(location: 0, length: source.length)).map {
            "variable:" + source.substring(with: $0.range)
        }
        return result.sorted()
    }

    /// Removes comments while retaining string contents, line numbers, raw strings, and nested block comments.
    static func withoutComments(_ source: String) -> String {
        let chars = Array(source)
        var output = chars
        var index = 0
        var blockDepth = 0
        var lineComment = false
        var terminator: [Character] = []
        var escape: [Character] = []
        func matches(_ token: [Character], at position: Int) -> Bool {
            !token.isEmpty && position + token.count <= chars.count
                && Array(chars[position..<(position + token.count)]) == token
        }
        func blank(_ position: Int) {
            if chars[position] != "\n" && chars[position] != "\r" { output[position] = " " }
        }
        while index < chars.count {
            if lineComment {
                if chars[index] == "\n" { lineComment = false } else { blank(index) }
                index += 1
            } else if blockDepth > 0 {
                if matches(Array("/*"), at: index) {
                    blockDepth += 1
                    blank(index)
                    blank(index + 1)
                    index += 2
                } else if matches(Array("*/"), at: index) {
                    blockDepth -= 1
                    blank(index)
                    blank(index + 1)
                    index += 2
                } else {
                    blank(index)
                    index += 1
                }
            } else if !terminator.isEmpty {
                if matches(escape, at: index) {
                    index = min(chars.count, index + escape.count + 1)
                } else if matches(terminator, at: index) {
                    index += terminator.count
                    terminator = []
                } else {
                    index += 1
                }
            } else if matches(Array("//"), at: index) {
                lineComment = true
                blank(index)
                blank(index + 1)
                index += 2
            } else if matches(Array("/*"), at: index) {
                blockDepth = 1
                blank(index)
                blank(index + 1)
                index += 2
            } else {
                var quote = index
                while quote < chars.count && chars[quote] == "#" { quote += 1 }
                if quote < chars.count && chars[quote] == "\"" {
                    let hashes = Array(repeating: Character("#"), count: quote - index)
                    let quotes = matches(Array("\"\"\""), at: quote) ? Array("\"\"\"") : Array("\"")
                    terminator = quotes + hashes
                    escape = Array("\\") + hashes
                    index = quote + quotes.count
                } else {
                    index += 1
                }
            }
        }
        return String(output)
    }

    static func cjkLines(_ source: String) -> [String] {
        let han = try! NSRegularExpression(pattern: #"\p{Han}"#)
        return withoutComments(source).components(separatedBy: .newlines).map {
            $0.trimmingCharacters(in: .whitespaces)
        }.filter { han.firstMatch(in: $0, range: NSRange($0.startIndex..., in: $0)) != nil }
    }
}

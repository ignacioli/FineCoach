import CryptoKit
import Foundation
import XCTest

@testable import FineCoach

// fictional-data: public Android interoperability fixtures, never coach/student data.
final class InteropAndroidGoldenReaderTests: XCTestCase {
    private struct Meta: Decodable { let tags: [String] }
    private struct Manifest: Decodable {
        let version: Int
        let count: Int
        let meta: Meta
        let vectors: [Vector]
    }
    private struct Vector: Decodable {
        let id: String
        let path: String
        let sha256: String
        let androidAdapter: String
        let iosAdapter: String
        let kind: String
        let passwordKey: String
        let expectedPath: String
    }
    private struct Expected: Decodable {
        let meta: Meta
        let plaintextSHA256: String
        let frames: [Frame]
    }
    private struct Frame: Decodable {
        let section: Int
        let jsonUTF8: String
    }

    func testFcbkAndroidGoldensDecodeWithExistingImporter() throws { try verify(format: "fcbk") }
    func testFcpaAndroidGoldensDecodeWithExistingCodec() throws { try verify(format: "fcpa") }

    /// Android exports only custom metrics in section 15, while measurements may reference built-in metric IDs.
    func testAndroidFcbkWithBuiltInMetricReferenceDecodesAndKeepsCustomOnlyMetricSection() throws {
        let repo = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        let root = repo.appendingPathComponent("shared/contracts", isDirectory: true)
        let manifest = try JSONDecoder().decode(
            Manifest.self, from: Data(contentsOf: root.appendingPathComponent("manifest-android.json")))
        let entry = try XCTUnwrap(manifest.vectors.first { $0.iosAdapter == "s4.fcbk.builtin-ref" })
        let bytes = try Data(contentsOf: root.appendingPathComponent(entry.path))
        XCTAssertEqual(digest(bytes), entry.sha256)
        let expected = try JSONDecoder().decode(
            Expected.self, from: Data(contentsOf: root.appendingPathComponent(entry.expectedPath)))
        var target = Data()
        for frame in expected.frames {
            let json = Data(frame.jsonUTF8.utf8)
            target.append(UInt8(truncatingIfNeeded: frame.section))
            for shift in stride(from: 24, through: 0, by: -8) {
                target.append(UInt8(truncatingIfNeeded: UInt32(json.count) >> UInt32(shift)))
            }
            target.append(json)
        }
        let parameters = try XCTUnwrap(
            JSONSerialization.jsonObject(with: Data(contentsOf: root.appendingPathComponent("fcbk/params.json")))
                as? [String: Any])
        let password = try XCTUnwrap(parameters[entry.passwordKey] as? String)
        let plaintext = try BackupContainerCodec.decrypt(
            container: bytes, password: BackupPassword(importing: password))
        XCTAssertEqual(plaintext, target)
        let inventory = try BackupInventoryMapper.decodeFrames(plaintext)
        XCTAssertEqual(try BackupInventoryMapper.encodeFrames(inventory), target)
        XCTAssertEqual(inventory.bodyMetrics.count, 1)
        XCTAssertTrue(inventory.bodyMetrics.allSatisfy { $0.kind == .custom })
        let builtInIDs = Set(BuiltInBodyMetric.allCases.map(\.id))
        XCTAssertTrue(inventory.bodyMeasurements.contains { builtInIDs.contains($0.metricID) })
    }

    private func verify(format: String) throws {
        // Keep repository fixture lookup independent from the XCTest runner working directory.
        let repo = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        let root = repo.appendingPathComponent("shared/contracts", isDirectory: true)
        func read(_ path: String) throws -> Data {
            let url = root.appendingPathComponent(path).standardizedFileURL.resolvingSymlinksInPath()
            guard url.path.hasPrefix(root.resolvingSymlinksInPath().path + "/") else {
                throw ReaderFailure.invalidPath
            }
            // Missing vectors/manifest are errors, never skip.
            return try Data(contentsOf: url)
        }
        let manifest = try JSONDecoder().decode(Manifest.self, from: read("manifest-android.json"))
        XCTAssertEqual(manifest.version, 1)
        XCTAssertEqual(manifest.meta.tags, ["fictional-data"])
        XCTAssertEqual(manifest.count, manifest.vectors.count)
        XCTAssertEqual(manifest.count, 5)
        XCTAssertEqual(Set(manifest.vectors.map(\.id)).count, 5)
        let entries = manifest.vectors.filter { $0.iosAdapter == "s4.\(format)" }
        XCTAssertEqual(entries.count, 2)
        XCTAssertEqual(Set(entries.map(\.passwordKey)), ["passwordNFC", "passwordNFD"])
        let parameters = try XCTUnwrap(
            JSONSerialization.jsonObject(with: read("\(format)/params.json")) as? [String: Any])
        for entry in entries {
            XCTAssertEqual(entry.kind, "container")
            XCTAssertEqual(entry.androidAdapter, entry.iosAdapter)
            XCTAssertTrue(entry.path.hasPrefix("\(format)/android/"))
            let bytes = try read(entry.path)
            XCTAssertEqual(digest(bytes), entry.sha256, entry.id)
            let expected = try JSONDecoder().decode(Expected.self, from: read(entry.expectedPath))
            XCTAssertEqual(expected.meta.tags, ["fictional-data"])
            var target = Data()
            for frame in expected.frames {
                let json = Data(frame.jsonUTF8.utf8)
                guard frame.section >= 1, frame.section <= (format == "fcbk" ? 16 : 8),
                    json.count <= Int(UInt32.max)
                else { throw ReaderFailure.invalidFrame }
                if format == "fcpa" { target.append(UInt8(truncatingIfNeeded: frame.section >> 8)) }
                target.append(UInt8(truncatingIfNeeded: frame.section))
                let length = UInt32(json.count)
                for shift in stride(from: 24, through: 0, by: -8) {
                    target.append(UInt8(truncatingIfNeeded: length >> UInt32(shift)))
                }
                target.append(json)
            }
            XCTAssertEqual(digest(target), expected.plaintextSHA256, entry.id)
            // Both normalized password forms must decode each Android container.
            for key in ["passwordNFC", "passwordNFD"] {
                let password = try XCTUnwrap(parameters[key] as? String)
                let plaintext: Data
                if format == "fcbk" {
                    XCTAssertEqual(FineCoachBackupV1.iterations, 600_000)
                    plaintext = try BackupContainerCodec.decrypt(
                        container: bytes, password: BackupPassword(importing: password))
                    let inventory = try BackupInventoryMapper.decodeFrames(plaintext)
                    XCTAssertEqual(try BackupInventoryMapper.encodeFrames(inventory), target, entry.id)
                } else {
                    XCTAssertEqual(ArchiveFileV1.iterations, 600_000)
                    let snapshot = try ArchiveFileCodec.decode(
                        file: bytes, password: ArchivePassword(importing: password))
                    plaintext = try ArchiveFileCodec.encodePayload(snapshot).plaintext
                }
                XCTAssertEqual(plaintext, target, entry.id)
                XCTAssertEqual(digest(plaintext), expected.plaintextSHA256, entry.id)
            }
        }
    }

    private enum ReaderFailure: Error { case invalidPath, invalidFrame }
    private func digest(_ data: Data) -> String {
        SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }
}

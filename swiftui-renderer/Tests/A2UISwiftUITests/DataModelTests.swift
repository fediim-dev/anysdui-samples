import XCTest

@testable import A2UISwiftUI

final class DataModelTests: XCTestCase {
    func testTildeEscapes() throws {
        var doc: JSONValue = .object([:])
        try doc.set(.number(1), at: "/a~1b")
        try doc.set(.number(2), at: "/m~0n")
        XCTAssertEqual(doc, .object(["a/b": .number(1), "m~n": .number(2)]))
        XCTAssertEqual(try doc.value(at: "/a~1b"), .number(1))
        XCTAssertEqual(try doc.value(at: "/m~0n"), .number(2))
    }

    func testArrayIndexAndAppend() throws {
        var doc: JSONValue = .object(["xs": .array([.number(1), .number(2)])])
        XCTAssertEqual(try doc.value(at: "/xs/1"), .number(2))
        try doc.set(.number(9), at: "/xs/0")
        try doc.set(.number(3), at: "/xs/-")
        XCTAssertEqual(try doc.value(at: "/xs"), .array([.number(9), .number(2), .number(3)]))
    }

    func testOutOfRangeIndexThrows() {
        var doc: JSONValue = .object(["xs": .array([.number(1)])])
        XCTAssertThrowsError(try doc.set(.number(1), at: "/xs/5"))
    }

    func testRootReplace() throws {
        var doc: JSONValue = .object(["a": .number(1)])
        try doc.set(.string("new"), at: "")
        XCTAssertEqual(doc, .string("new"))
    }

    func testRemove() throws {
        var doc: JSONValue = .object(["a": .number(1), "xs": .array([.number(1), .number(2)])])
        try doc.set(nil, at: "/a")
        try doc.set(nil, at: "/xs/0")
        XCTAssertEqual(doc, .object(["xs": .array([.number(2)])]))
    }

    func testSetCreatesIntermediateObjects() throws {
        var doc: JSONValue = .object([:])
        try doc.set(.bool(true), at: "/a/b/c")
        XCTAssertEqual(try doc.value(at: "/a/b/c"), .bool(true))
        XCTAssertNil(try doc.value(at: "/a/x"))
    }
}

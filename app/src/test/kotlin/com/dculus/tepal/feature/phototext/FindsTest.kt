package com.dculus.tepal.feature.phototext

import com.dculus.tepal.feature.phototext.FindKind.Amount
import com.dculus.tepal.feature.phototext.FindKind.Date
import com.dculus.tepal.feature.phototext.FindKind.Email
import com.dculus.tepal.feature.phototext.FindKind.Phone
import com.dculus.tepal.feature.phototext.FindKind.Total
import com.dculus.tepal.feature.phototext.FindKind.Web
import org.junit.Assert.assertEquals
import org.junit.Test

class FindsTest {
    private fun finds(vararg rows: String) = findsIn(rows.toList()).map { it.kind to it.text }

    private fun only(kind: FindKind, row: String) = findsIn(listOf(row)).filter { it.kind == kind }.map { it.text }

    @Test
    fun `a bill gives its total, phone, date, email and website, in that order`() {
        assertEquals(
            listOf(
                Total to "₹1,284.00", Phone to "044 2815 1234", Date to "12/05/2026",
                Email to "hello@teahouse.in", Web to "www.teahouse.in",
            ),
            finds(
                "Tea House", "www.teahouse.in hello@teahouse.in", "Ph: 044 2815 1234", "GSTIN 33AABCT1332L1ZV",
                "Bill No: 9840012345 Date: 12/05/2026", "Masala tea 2 ₹80.00", "Sub Total ₹1,222.00", "Total ₹1,284.00",
            ),
        )
    }

    @Test
    fun `amounts are written in many ways`() {
        for (amount in listOf("₹240", "₹ 1,28,400.50", "Rs. 99", "Rs 1,200/-", "INR 500.00", "$12.99", "€ 1.50", "£3,000", "12,50 €", "150/-")) {
            assertEquals(listOf(amount), only(Amount, "Paid $amount today"))
        }
        assertEquals(emptyList<String>(), only(Amount, "Chairs 12 and 1999"))
    }

    @Test
    fun `the last total counts, also without a sign, and hides the other prices`() {
        assertEquals(listOf(Total to "236.00"), finds("Tea ₹100.00", "Total 200.00", "Grand Total 236.00"))
        assertEquals(listOf(Total to "£9.50"), finds("TOTAL 3 items £9.50"))
        assertEquals(emptyList<Pair<FindKind, String>>(), finds("Total items 12"))
    }

    @Test
    fun `without a total there are at most three amounts`() {
        assertEquals(listOf("₹1", "₹2", "₹3"), finds("₹1 ₹2", "₹3", "₹4").map { it.second })
    }

    @Test
    fun `phone numbers of India and of elsewhere`() {
        for (number in listOf("9840012345", "98400 12345", "+91 98400 12345", "+44 20 7946 0958", "(212) 555-0147", "1800 425 1234", "04428151234")) {
            assertEquals(listOf(number), only(Phone, number))
        }
        assertEquals(listOf("2815 1234"), only(Phone, "Phone 2815 1234"))
        assertEquals(listOf("98400 12345", "98400 54321"), only(Phone, "Call 98400 12345, 98400 54321"))
    }

    @Test
    fun `other long numbers are not phone numbers`() {
        for (row in listOf(
            "Invoice 9840012345", "A/c 123456789012", "4111 1111 1111 1111", "600017", "2026-05-12", "12.05.2026 14:30",
            "UPI Ref 412345678901", "33AABCT1332L1ZV", "0000000000", "₹98,40,012",
        )) {
            assertEquals(row, emptyList<String>(), only(Phone, row))
        }
    }

    @Test
    fun `dates in the usual ways`() {
        for (date in listOf("12/05/2026", "5.12.26", "2026-05-12", "12 May 2026", "12th May, 2026", "12-MAY-26", "May 12, 2026", "3 Jan")) {
            assertEquals(listOf(date), only(Date, "On $date"))
        }
        for (row in listOf("45/67/2026", "1.2.3.4", "99 May 1999 ok 99", "Mayor 12", "24/7", "10-12")) {
            assertEquals(row, emptyList<String>(), only(Date, row))
        }
    }

    @Test
    fun `addresses on the web, without the full stop after them`() {
        assertEquals(listOf("https://example.org/a?b=1"), only(Web, "See https://example.org/a?b=1."))
        assertEquals(listOf("teahouse.co.uk"), only(Web, "teahouse.co.uk"))
        assertEquals(listOf("example.com/menu"), only(Web, "example.com/menu"))
        assertEquals(emptyList<String>(), only(Web, "a.b@example.com"))
        assertEquals(emptyList<String>(), only(Web, "Mr.Smith 12.50 end.In"))
        assertEquals(listOf("a.b@example.com"), only(Email, "Mail: a.b@example.com."))
    }

    @Test
    fun `the same thing twice is one find, and plain words are none`() {
        assertEquals(1, finds("9840012345", "9840012345").size)
        assertEquals(emptyList<Pair<FindKind, String>>(), finds("Mind the gap", "", "नमस्ते"))
    }

    @Test
    fun `a page of digits does not take long`() {
        val start = System.nanoTime()
        findsIn(List(400) { "1 2 3 4 5 6 7 8 9 0 ".repeat(6) + "a.a.a.a.a.a.a.a.a.a.a.a.a-a-a-a-a-a-a-a@" })
        assert(System.nanoTime() - start < 3_000_000_000)
    }
}

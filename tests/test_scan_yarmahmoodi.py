import unittest
from scripts.scan_yarmahmoodi import PageParser, parse_rows, normalize_name, page_url, candidate_id

class YarmahmoodiParserTests(unittest.TestCase):
    def test_extracts_pagination_and_row_fields(self):
        html = """
        <a href="/namha/rokhdad/خیزش-دی-۱۴۰۴/15/">۱۵</a>
        <table><tr><th>نام</th><th>سن</th><th>تاریخ</th><th>شهر</th><th>سرنوشت</th></tr>
        <tr><td><a href="/namha/person/soroush/">سروش سلیمانی</a></td>
        <td>۲۷</td><td>۱۳ دی ۱۴۰۴</td><td>هفشجان</td><td>در اعتراضات کشته شد</td></tr></table>
        """
        parser = PageParser()
        parser.feed(html)
        self.assertIn("/namha/rokhdad/خیزش-دی-۱۴۰۴/15/", parser.links)
        rows = parse_rows(parser, 1)
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["name"], "سروش سلیمانی")
        self.assertEqual(rows[0]["age_as_listed"], "۲۷")
        self.assertEqual(rows[0]["date_as_listed"], "۱۳ دی ۱۴۰۴")
        self.assertEqual(rows[0]["city_as_listed"], "هفشجان")
        self.assertIn("/namha/person/soroush/", rows[0]["individual_source_url"])

    def test_distinct_age_or_status_variants_are_preserved(self):
        first = candidate_id("نام آزمایشی", "۲۷", "۱۳ دی ۱۴۰۴", "هفشجان", "کشته شد", False)
        second = candidate_id("نام آزمایشی", "۲۸", "۱۳ دی ۱۴۰۴", "هفشجان", "کشته شد", False)
        self.assertNotEqual(first, second)

    def test_source_url_is_ascii_safe(self):
        self.assertTrue(page_url(1).isascii())

    def test_name_normalization(self):
        self.assertEqual(normalize_name("سروش‌ سلیمانی"), normalize_name("سروش سلیمانی"))

if __name__ == "__main__":
    unittest.main()

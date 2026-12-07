package com.example.printtrack;

import com.example.printtrack.config.ApiConfig;
import com.example.printtrack.model.PrintRequest;
import com.example.printtrack.model.User;
import com.example.printtrack.network.ApiResponse;
import com.example.printtrack.notifications.JobNotificationHelper;
import com.example.printtrack.util.PdfFileUtils;
import com.example.printtrack.util.PrintRequestFilter;
import com.example.printtrack.util.RequestValidator;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for PrintTrack validation, domain rules, PDF checks, and models.
 */
public class PrintTrackUnitTest {

    @Test
    public void apiConfig_acceptsPublicDomainsAndAllowsIpv4OnlyInDebugMode() {
        assertTrue(ApiConfig.isAllowedDomainUrl("https://printtrack.atwebpages.com/api/"));
        assertTrue(ApiConfig.isAllowedDomainUrl("http://campus-print.example.edu/api"));

        assertFalse(ApiConfig.isAllowedDomainUrl("http://localhost/api/"));
        assertFalse(ApiConfig.isAllowedDomainUrl("http://127.0.0.1/api/"));
        assertFalse(ApiConfig.isAllowedDomainUrl("http://10.0.2.2/printtrack/api/"));
        assertFalse(ApiConfig.isAllowedDomainUrl("https://192.168.1.50/api/"));
        assertFalse(ApiConfig.isAllowedDomainUrl("http://[::1]/api/"));
        assertFalse(ApiConfig.isAllowedDomainUrl("ftp://printtrack.atwebpages.com/api/"));
        assertFalse(ApiConfig.isAllowedDomainUrl(""));

        assertTrue(ApiConfig.isAllowedUrl("http://172.16.13.86/printtrack/api/", true));
        assertTrue(ApiConfig.isAllowedUrl("http://10.0.2.2/printtrack/api/", true));
        assertFalse(ApiConfig.isAllowedUrl("http://localhost/printtrack/api/", true));
    }

    @Test
    public void requestValidator_validatesPrintFieldsAndCredentials() {
        assertNull(RequestValidator.validateDocumentTitle("Semester Exam Paper"));
        assertNotNull(RequestValidator.validateDocumentTitle("   "));

        assertEquals(Integer.valueOf(12), RequestValidator.parsePositiveInt("12"));
        assertNull(RequestValidator.parsePositiveInt("0"));
        assertNull(RequestValidator.parsePositiveInt("-3"));
        assertNull(RequestValidator.parsePositiveInt("abc"));

        assertEquals(Integer.valueOf(1), RequestValidator.parsePageCount("1"));
        assertEquals(Integer.valueOf(600), RequestValidator.parsePageCount("600"));
        assertNull(RequestValidator.parsePageCount("0"));
        assertNull(RequestValidator.parsePageCount("601"));

        assertEquals(Integer.valueOf(1), RequestValidator.parseCopies("1"));
        assertEquals(Integer.valueOf(500), RequestValidator.parseCopies("500"));
        assertNull(RequestValidator.parseCopies("0"));
        assertNull(RequestValidator.parseCopies("501"));

        assertNull(RequestValidator.validateUsername("staff_1.campus"));
        assertNotNull(RequestValidator.validateUsername("ab"));
        assertNotNull(RequestValidator.validateUsername("bad user!"));

        assertNull(RequestValidator.validatePassword("StaffPass123!"));
        assertNotNull(RequestValidator.validatePassword("12345"));

        assertNull(RequestValidator.validateSetupCode("AB12-CD34"));
        assertNull(RequestValidator.validateSetupCode("AB12CD34"));
        assertNotNull(RequestValidator.validateSetupCode("AB12"));
        assertNotNull(RequestValidator.validateSetupCode(""));
    }

    @Test
    public void pdfFileUtils_validatesPdfMagicHeaderAndFormatsSummary() {
        assertTrue(PdfFileUtils.isValidPdfHeader("%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(PdfFileUtils.isValidPdfHeader("NOTPDF".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(PdfFileUtils.isValidPdfHeader(new byte[]{1, 2, 3}));
        assertFalse(PdfFileUtils.isValidPdfHeader(null));

        PdfFileUtils.SelectedPdf detected = new PdfFileUtils.SelectedPdf("exam.pdf", new byte[2048], 12);
        assertEquals("Selected: exam.pdf (2.0 KB • 12 pages)", PdfFileUtils.formatSelectedSummary(detected));

        PdfFileUtils.SelectedPdf fallback = new PdfFileUtils.SelectedPdf("locked.pdf", new byte[1024], 0);
        assertEquals("Selected: locked.pdf (1.0 KB • enter page count manually)", PdfFileUtils.formatSelectedSummary(fallback));
    }

    @Test
    public void userAndPrintRequestModels_exposeRolesAndDisplayLabels() {
        User staff = new User(1, "Campus Staff", "staff1", User.ROLE_STAFF_REQUESTER);
        User operator = new User(2, "Print Operator", "operator1", User.ROLE_PRINT_OPERATOR);

        assertTrue(staff.isStaffRequester());
        assertFalse(staff.isPrintOperator());
        assertEquals("Staff Requester", staff.getRoleDisplayName());

        assertTrue(operator.isPrintOperator());
        assertFalse(operator.isStaffRequester());
        assertEquals("Print Operator", operator.getRoleDisplayName());

        PrintRequest pending = new PrintRequest(
                10, 1, "Campus Staff", "staff1", "Lab Sheet",
                4, 2, PrintRequest.MODE_BW, "uploads/a.pdf", "a.pdf",
                PrintRequest.STATUS_PENDING, PrintRequest.STATUS_PENDING, false,
                "2026-12-07 10:00:00", null
        );
        assertTrue(pending.isPending());
        assertEquals("Pending", pending.getDisplayStatusLabel());
        assertEquals("Black & White", pending.getPrintModeLabel());

        PrintRequest cancelled = new PrintRequest(
                11, 1, "Campus Staff", "staff1", "Old Draft",
                2, 1, PrintRequest.MODE_COLOR, "uploads/b.pdf", "b.pdf",
                PrintRequest.STATUS_PENDING, PrintRequest.STATUS_CANCELLED, true,
                "2026-12-07 09:00:00", "2026-12-07 09:05:00"
        );
        assertFalse(cancelled.isPending());
        assertTrue(cancelled.isCancelled());
        assertEquals("Cancelled", cancelled.getDisplayStatusLabel());
        assertEquals("Color", cancelled.getPrintModeLabel());
    }

    @Test
    public void apiResponse_flagsNetworkFailureDistinctFromHttpErrors() {
        ApiResponse<String> netFail = ApiResponse.networkFailure("Cannot reach server");
        assertFalse(netFail.isSuccess());
        assertTrue(netFail.isNetworkError());
        assertEquals(0, netFail.getHttpStatus());

        ApiResponse<String> forbidden = ApiResponse.error(403, "Forbidden");
        assertFalse(forbidden.isSuccess());
        assertFalse(forbidden.isNetworkError());
        assertEquals(403, forbidden.getHttpStatus());
    }

    @Test
    public void printRequestFilter_filtersByStatusAndSearchQuery() {
        PrintRequest r1 = new PrintRequest(
                1, 1, "Alice Moyo", "alice", "Midterm Exam",
                10, 2, PrintRequest.MODE_BW, "uploads/1.pdf", "1.pdf",
                PrintRequest.STATUS_PENDING, PrintRequest.STATUS_PENDING, false,
                "2026-12-07 10:00:00", null
        );
        PrintRequest r2 = new PrintRequest(
                2, 2, "Bob Ndlovu", "bob", "Campus Newsletter",
                4, 5, PrintRequest.MODE_COLOR, "uploads/2.pdf", "2.pdf",
                PrintRequest.STATUS_READY, PrintRequest.STATUS_READY, false,
                "2026-12-07 10:15:00", null
        );
        PrintRequest r3 = new PrintRequest(
                3, 1, "Alice Moyo", "alice", "Old Draft",
                2, 1, PrintRequest.MODE_BW, "uploads/3.pdf", "3.pdf",
                PrintRequest.STATUS_PENDING, PrintRequest.STATUS_CANCELLED, true,
                "2026-12-07 09:00:00", "2026-12-07 09:10:00"
        );
        List<PrintRequest> all = Arrays.asList(r1, r2, r3);

        assertEquals(3, PrintRequestFilter.filter(all, "", PrintRequestFilter.FILTER_ALL).size());
        assertEquals(1, PrintRequestFilter.filter(all, "", PrintRequest.STATUS_PENDING).size());
        assertEquals(1, PrintRequestFilter.filter(all, "bob", PrintRequestFilter.FILTER_ALL).size());
        assertEquals(1, PrintRequestFilter.filter(all, "midterm", PrintRequest.STATUS_PENDING).size());
        assertEquals(0, PrintRequestFilter.filter(all, "midterm", PrintRequest.STATUS_READY).size());
    }

    @Test
    public void jobNotificationHelper_detectsStaffStatusUpdatesAndNewOperatorJobs() {
        User staff = new User(1, "Campus Staff", "staff1", User.ROLE_STAFF_REQUESTER);
        User operator = new User(2, "Print Operator", "operator1", User.ROLE_PRINT_OPERATOR);

        PrintRequest inProgressJob = new PrintRequest(
                10, 1, "Campus Staff", "staff1", "Exam Paper",
                5, 2, PrintRequest.MODE_BW, "uploads/10.pdf", "10.pdf",
                PrintRequest.STATUS_IN_PROGRESS, PrintRequest.STATUS_IN_PROGRESS, false,
                "2026-12-07 10:00:00", null
        );
        PrintRequest readyJob = new PrintRequest(
                11, 1, "Campus Staff", "staff1", "Lab Manual",
                12, 1, PrintRequest.MODE_COLOR, "uploads/11.pdf", "11.pdf",
                PrintRequest.STATUS_READY, PrintRequest.STATUS_READY, false,
                "2026-12-07 10:05:00", null
        );
        PrintRequest otherStaffJob = new PrintRequest(
                12, 99, "Other Staff", "other", "Other Doc",
                3, 1, PrintRequest.MODE_BW, "uploads/12.pdf", "12.pdf",
                PrintRequest.STATUS_READY, PrintRequest.STATUS_READY, false,
                "2026-12-07 10:10:00", null
        );

        Map<Integer, String> staffPrev = new HashMap<>();
        staffPrev.put(10, PrintRequest.STATUS_PENDING);
        staffPrev.put(11, PrintRequest.STATUS_IN_PROGRESS);
        staffPrev.put(12, PrintRequest.STATUS_IN_PROGRESS);

        List<JobNotificationHelper.NotificationEvent> staffEvents = JobNotificationHelper.detectNotifications(
                staff,
                staffPrev,
                Arrays.asList(inProgressJob, readyJob, otherStaffJob)
        );
        assertEquals(2, staffEvents.size());
        assertEquals("Printing Started", staffEvents.get(0).title);
        assertEquals("Print Job Ready for Pickup", staffEvents.get(1).title);

        // Also verify pending -> ready between poll intervals notifies requester as Ready.
        List<JobNotificationHelper.NotificationEvent> directReady = JobNotificationHelper.detectNotifications(
                staff,
                Collections.singletonMap(11, PrintRequest.STATUS_PENDING),
                Collections.singletonList(readyJob)
        );
        assertEquals(1, directReady.size());
        assertEquals("Print Job Ready for Pickup", directReady.get(0).title);

        PrintRequest newPending = new PrintRequest(
                15, 1, "Campus Staff", "staff1", "Course Outline",
                4, 3, PrintRequest.MODE_BW, "uploads/15.pdf", "15.pdf",
                PrintRequest.STATUS_PENDING, PrintRequest.STATUS_PENDING, false,
                "2026-12-07 10:20:00", null
        );
        List<JobNotificationHelper.NotificationEvent> opEvents = JobNotificationHelper.detectNotifications(
                operator,
                Collections.singletonMap(10, PrintRequest.STATUS_IN_PROGRESS),
                Arrays.asList(inProgressJob, newPending)
        );
        assertEquals(1, opEvents.size());
        assertEquals("New Print Request", opEvents.get(0).title);
        assertTrue(opEvents.get(0).message.contains("Campus Staff"));
    }
}

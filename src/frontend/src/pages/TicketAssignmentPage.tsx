import {
  Alert,
  Button,
  Container,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import type { TFunction } from "i18next";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import {
  assignTicket,
  attendNextPatient,
  listWaitingTickets,
  toApiError,
} from "../api/tickets";
import type { TicketAssignment, WaitingTicket } from "../api/tickets";
import { DATE_LOCALE, errorMessage } from "../i18n";

const LEVELS = ["1", "2", "3", "4", "5"] as const;
const DEFAULT_LEVEL = "3";

const EMPTY_FORM = {
  patientId: "",
  document: "",
  firstName: "",
  lastName: "",
  level: DEFAULT_LEVEL,
};

interface Feedback {
  severity: "success" | "info" | "warning" | "error";
  text: string;
}

// Date and time: after midnight the queue can still hold tickets of the previous day.
function formatArrival(instant: string): string {
  return new Date(instant).toLocaleString(DATE_LOCALE, { hour12: false });
}

function toFeedback(assignment: TicketAssignment, t: TFunction): Feedback {
  if (assignment.immediateCare || assignment.ticketNumber === null) {
    return {
      severity: "warning",
      text: t("tickets.immediateCare", { patientId: assignment.patientId }),
    };
  }
  return {
    severity: "success",
    text: t("tickets.assigned", {
      ticketNumber: assignment.ticketNumber,
      position: assignment.position ?? 0,
    }),
  };
}

function toCallFeedback(ticket: WaitingTicket | null, t: TFunction): Feedback {
  if (ticket === null) {
    return { severity: "info", text: t("tickets.nobodyToCall") };
  }
  return {
    severity: "success",
    text: t("tickets.called", {
      ticketNumber: ticket.ticketNumber,
      level: ticket.level,
      patientId: ticket.patientId,
    }),
  };
}

/**
 * REQ-04: plays the role of Triage. It sends a patient and a triage level to
 * the ticket assigner and shows the assigned ticket and the waiting queue.
 * SCRUM-28: it also calls the next patient, which leaves the queue.
 */
export default function TicketAssignmentPage() {
  const { t } = useTranslation();
  const [form, setForm] = useState(EMPTY_FORM);
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<Feedback | null>(null);
  const [queue, setQueue] = useState<WaitingTicket[]>([]);
  const [loading, setLoading] = useState(true);
  const [queueError, setQueueError] = useState<string | null>(null);
  const [calling, setCalling] = useState(false);
  const [callFeedback, setCallFeedback] = useState<Feedback | null>(null);

  async function loadQueue() {
    try {
      setQueue(await listWaitingTickets());
      setQueueError(null);
    } catch (error) {
      setQueueError(errorMessage(toApiError(error).code));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadQueue();
  }, []);

  function handleChange(event: { target: { name: string; value: string } }) {
    const { name, value } = event.target;
    setForm((previous) => ({ ...previous, [name]: value }));
  }

  async function handleSubmit(event: { preventDefault: () => void }) {
    event.preventDefault();
    setSubmitting(true);
    setFeedback(null);
    try {
      const assignment = await assignTicket({
        ...form,
        level: Number(form.level),
      });
      setFeedback(toFeedback(assignment, t));
      setForm({ ...EMPTY_FORM, level: form.level });
      await loadQueue();
    } catch (error) {
      setFeedback({
        severity: "error",
        text: errorMessage(toApiError(error).code),
      });
    } finally {
      setSubmitting(false);
    }
  }

  async function handleCallNext() {
    setCalling(true);
    setCallFeedback(null);
    try {
      setCallFeedback(toCallFeedback(await attendNextPatient(), t));
      await loadQueue();
    } catch (error) {
      setCallFeedback({
        severity: "error",
        text: errorMessage(toApiError(error).code),
      });
    } finally {
      setCalling(false);
    }
  }

  return (
    <Container maxWidth="md" sx={{ py: 4 }}>
      <Typography variant="h4" component="h1">
        {t("tickets.title")}
      </Typography>
      <Typography color="text.secondary" sx={{ mb: 3 }}>
        {t("tickets.subtitle")}
      </Typography>

      <Paper variant="outlined" sx={{ p: 3, mb: 3 }}>
        <Typography variant="h6" component="h2" sx={{ mb: 2 }}>
          {t("tickets.formTitle")}
        </Typography>
        <form onSubmit={handleSubmit} noValidate>
          <Stack spacing={2}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                fullWidth
                autoFocus
                name="patientId"
                label={t("tickets.patientId")}
                value={form.patientId}
                onChange={handleChange}
                autoComplete="off"
              />
              <TextField
                fullWidth
                name="document"
                label={t("tickets.document")}
                value={form.document}
                onChange={handleChange}
                autoComplete="off"
              />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                fullWidth
                name="firstName"
                label={t("tickets.firstName")}
                value={form.firstName}
                onChange={handleChange}
                autoComplete="off"
              />
              <TextField
                fullWidth
                name="lastName"
                label={t("tickets.lastName")}
                value={form.lastName}
                onChange={handleChange}
                autoComplete="off"
              />
            </Stack>
            <TextField
              select
              name="level"
              label={t("tickets.level")}
              value={form.level}
              onChange={handleChange}
              slotProps={{ select: { native: true } }}
            >
              {LEVELS.map((level) => (
                <option key={level} value={level}>
                  {t(`tickets.levels.${level}`)}
                </option>
              ))}
            </TextField>
            <Button
              type="submit"
              variant="contained"
              disabled={submitting}
              sx={{ alignSelf: "flex-start" }}
            >
              {submitting ? t("tickets.submitting") : t("tickets.submit")}
            </Button>
            {feedback && (
              <Alert
                severity={feedback.severity}
                role={feedback.severity === "error" ? "alert" : "status"}
              >
                {feedback.text}
              </Alert>
            )}
          </Stack>
        </form>
      </Paper>

      <Paper variant="outlined" sx={{ p: 3 }}>
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={2}
          sx={{
            mb: 2,
            justifyContent: "space-between",
            alignItems: { xs: "flex-start", sm: "center" },
          }}
        >
          <Typography variant="h6" component="h2">
            {t("tickets.queueTitle")}
          </Typography>
          <Button
            variant="contained"
            onClick={() => void handleCallNext()}
            disabled={calling || queue.length === 0}
          >
            {calling ? t("tickets.calling") : t("tickets.callNext")}
          </Button>
        </Stack>
        {callFeedback && (
          <Alert
            severity={callFeedback.severity}
            role={callFeedback.severity === "error" ? "alert" : "status"}
            sx={{ mb: 2 }}
          >
            {callFeedback.text}
          </Alert>
        )}
        {queueError && <Alert severity="error">{queueError}</Alert>}
        {!queueError && loading && (
          <Typography color="text.secondary">{t("tickets.loading")}</Typography>
        )}
        {!queueError && !loading && queue.length === 0 && (
          <Typography color="text.secondary">
            {t("tickets.emptyQueue")}
          </Typography>
        )}
        {queue.length > 0 && (
          <TableContainer>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>{t("tickets.columns.ticketNumber")}</TableCell>
                  <TableCell>{t("tickets.columns.level")}</TableCell>
                  <TableCell>{t("tickets.columns.position")}</TableCell>
                  <TableCell>{t("tickets.columns.patientId")}</TableCell>
                  <TableCell>{t("tickets.columns.arrivalTime")}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {queue.map((ticket) => (
                  <TableRow key={`${ticket.ticketDate}-${ticket.ticketNumber}`}>
                    <TableCell>{ticket.ticketNumber}</TableCell>
                    <TableCell>{ticket.level}</TableCell>
                    <TableCell>{ticket.position}</TableCell>
                    <TableCell>{ticket.patientId}</TableCell>
                    <TableCell>{formatArrival(ticket.arrivalTime)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        )}
      </Paper>
    </Container>
  );
}

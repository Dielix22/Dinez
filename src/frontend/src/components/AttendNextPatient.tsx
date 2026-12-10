import { Alert, Button, Paper, Stack, Typography } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { attendNextPatient, toApiError } from "../api/tickets";
import { errorMessage } from "../i18n";

interface Feedback {
  severity: "success" | "info" | "error";
  text: string;
}

interface AttendNextPatientProps {
  /** Called after each call to the back end, so the page can refresh the queue. */
  onAttended: () => Promise<void> | void;
}

/**
 * Temporary control (SCRUM-28) standing in for the medical care module: it
 * takes the next patient of the waiting queue and says who was attended.
 */
export default function AttendNextPatient({
  onAttended,
}: AttendNextPatientProps) {
  const { t } = useTranslation();
  const [attending, setAttending] = useState(false);
  const [feedback, setFeedback] = useState<Feedback | null>(null);

  async function handleClick() {
    setAttending(true);
    setFeedback(null);
    try {
      const ticket = await attendNextPatient();
      setFeedback(
        ticket === null
          ? { severity: "info", text: t("tickets.next.empty") }
          : {
              severity: "success",
              text: t("tickets.next.attended", {
                ticketNumber: ticket.ticketNumber,
                patientId: ticket.patientId,
                level: ticket.level,
              }),
            },
      );
      await onAttended();
    } catch (error) {
      setFeedback({
        severity: "error",
        text: errorMessage(toApiError(error).code),
      });
    } finally {
      setAttending(false);
    }
  }

  return (
    <Paper variant="outlined" sx={{ p: 3, mb: 3 }}>
      <Typography variant="h6" component="h2" sx={{ mb: 2 }}>
        {t("tickets.next.title")}
      </Typography>
      <Stack spacing={2}>
        <Button
          variant="contained"
          disabled={attending}
          onClick={() => void handleClick()}
          sx={{ alignSelf: "flex-start" }}
        >
          {attending ? t("tickets.next.submitting") : t("tickets.next.submit")}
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
    </Paper>
  );
}

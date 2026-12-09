import { Button, Container, Stack, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";

export default function HelloWorldPage() {
  const { t } = useTranslation();

  return (
    <Container maxWidth="sm" sx={{ mt: 8 }}>
      <Stack spacing={4} sx={{ alignItems: "center" }}>
        <Typography variant="h3" component="h1" align="center">
          {t("helloWorld")}
        </Typography>
        <Button variant="contained" component={Link} to="/tickets">
          {t("home.goToTickets")}
        </Button>
      </Stack>
    </Container>
  );
}

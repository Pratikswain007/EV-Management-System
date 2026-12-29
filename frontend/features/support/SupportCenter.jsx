import React from "react";
import TicketList from "./TicketList";
import TicketDetails from "./TicketDetails";
import CreateTicket from "./CreateTicket";
export default function SupportCenter({ api, role, route }) {
  const [root, id] = route.split("/");
  return (
    <main className="portal support">
      {id && <a href={root}>← Support tickets</a>}
      {id === "new" && role === "customer" ? (
        <CreateTicket api={api} root={root} />
      ) : /^[1-9]\d*$/.test(id) ? (
        <TicketDetails api={api} role={role} id={id} />
      ) : (
        <TicketList api={api} role={role} root={root} />
      )}
    </main>
  );
}

package com.evms.Ev.managment.System.warranty;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class WarrantyNotices {
    private final JdbcClient db;
    private final NotificationEvents events;

    private record Due(long warrantyId,long customerId,LocalDate expiresOn,int remaining,long version) {}

    @Scheduled(fixedDelayString="${evms.warranty.poll-ms:60000}")
    @Transactional
    public void scan() {
        var due=db.sql("""
                SELECT warranty_id,customer_id,expires_on,DATEDIFF(expires_on,UTC_DATE()) AS remaining,version
                FROM warranty_details w WHERE NOT EXISTS (
                  SELECT 1 FROM warranty_requests r JOIN charger_warranties c ON c.warranty_id=r.successor_id
                  WHERE r.original_id=w.warranty_id AND c.state='VALID')
                AND next_notice<=UTC_DATE() AND coverage_status IN ('ACTIVE','EXPIRED')
                ORDER BY next_notice,warranty_id LIMIT 100
                """).query(Due.class).list();
        for (Due w:due) {
            // After downtime send only the most relevant outstanding notice.
            int threshold=w.remaining<0 ? -1 : w.remaining<=1 ? 1 : w.remaining<=7 ? 7 : 30;
            LocalDate next=switch(threshold) {
                case 30 -> w.expiresOn.minusDays(7);
                case 7 -> w.expiresOn.minusDays(1);
                case 1 -> w.expiresOn.plusDays(1);
                default -> null;
            };
            if (db.sql("""
                    UPDATE charger_warranties SET next_notice=? WHERE warranty_id=? AND version=?
                    AND state='VALID' AND next_notice<=UTC_DATE()
                    """).params(next,w.warrantyId,w.version).update()==1) {
                String type=threshold<0 ? "WARRANTY_EXPIRED" : "WARRANTY_EXPIRES_WITHIN_"+threshold+"_DAYS";
                events.record("CUSTOMER:"+w.customerId,type,"WARRANTY",w.warrantyId);
            }
        }
    }
}

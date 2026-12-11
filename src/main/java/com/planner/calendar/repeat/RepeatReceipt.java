package com.planner.calendar.repeat;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import com.planner.user.User;

/** Only the last 100 commands per account are retained; never store a title or body in the ledger. */
@Entity
@Table(name="repeat_receipts", uniqueConstraints=@UniqueConstraint(columnNames={"owner_id","request_key"}),
        indexes=@Index(columnList="owner_id,id"))
class RepeatReceipt {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="owner_id", nullable=false)
    @OnDelete(action=OnDeleteAction.CASCADE) User owner;
    @Column(name="request_key",nullable=false,length=36) String requestKey;
    @Column(nullable=false,length=64) String digest;
    @Column(nullable=false) int affected;
    protected RepeatReceipt() {}
    RepeatReceipt(User owner,String key,String digest,int affected) {
        this.owner=owner; this.requestKey=key; this.digest=digest; this.affected=affected;
    }
}

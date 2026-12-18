package com.planner.common;

import com.planner.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "creation_receipts", uniqueConstraints = @UniqueConstraint(columnNames = {"owner_id", "request_key"}))
class CreationReceipt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    User owner;
    @Column(name = "request_key", length = 64, nullable = false)
    String requestKey;
    @Column(length = 64, nullable = false)
    String digest;
}

package com.planner.garden;

import com.planner.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "garden_accounts")
class GardenAccount {
    @Id Long id;

    @OneToOne(optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    User owner;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    String snapshot;

    long revision;
    int dailyLimit;

    protected GardenAccount() {}

    GardenAccount(User owner) {
        this.owner = owner;
    }
}

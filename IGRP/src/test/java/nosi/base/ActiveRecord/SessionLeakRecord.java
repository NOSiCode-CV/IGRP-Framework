package nosi.base.ActiveRecord;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import nosi.webapps.igrp.dao.IGRPBaseActiveRecord;

/** Entity used only by the tests of the session cleanup at the end of a request. */
@Entity
@Table(name = "session_leak_record")
public class SessionLeakRecord extends IGRPBaseActiveRecord<SessionLeakRecord> {

    private static final long serialVersionUID = 1L;

    @Id
    private Integer id;

    public SessionLeakRecord() {}

    public SessionLeakRecord(Integer id) {
        this.id = id;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }
}

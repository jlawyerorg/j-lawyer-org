package org.jlawyer.plugins.calculation;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Serializable data carrier for flexible timesheet table layout.
 * Contains per-timesheet-position placeholder data (ZEP_*), per-person
 * summary data (ZES_*), and formatted totals (ZE_SUM_DAUER / ZE_SUM_NETTO).
 */
public class FlexibleTimesheetTableData implements Serializable {

    private static final long serialVersionUID = 1L;

    private ArrayList<HashMap<String, String>> positions = new ArrayList<>();
    private ArrayList<HashMap<String, String>> personSums = new ArrayList<>();
    private String totalDuration = "";
    private String totalNet = "";

    public FlexibleTimesheetTableData() {
    }

    public ArrayList<HashMap<String, String>> getPositions() {
        return positions;
    }

    public void setPositions(ArrayList<HashMap<String, String>> positions) {
        this.positions = positions;
    }

    public ArrayList<HashMap<String, String>> getPersonSums() {
        return personSums;
    }

    public void setPersonSums(ArrayList<HashMap<String, String>> personSums) {
        this.personSums = personSums;
    }

    public String getTotalDuration() {
        return totalDuration;
    }

    public void setTotalDuration(String totalDuration) {
        this.totalDuration = totalDuration;
    }

    public String getTotalNet() {
        return totalNet;
    }

    public void setTotalNet(String totalNet) {
        this.totalNet = totalNet;
    }
}

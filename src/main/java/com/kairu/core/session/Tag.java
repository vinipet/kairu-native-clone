package com.kairu.core.session;

import java.util.Objects;

public class Tag {
  private String name;
  private Integer dailyQuota;
  private Integer weeklyQuota;

  public Tag(String name) {
    this(name, null, null);
  }

  public Tag(String name, Integer dailyQuota, Integer weeklyQuota) {
    this.name = name.toLowerCase().trim();
    this.dailyQuota = normalizeQuota(dailyQuota);
    this.weeklyQuota = normalizeQuota(weeklyQuota);
  }

  private static Integer normalizeQuota(Integer quota) {
    if (quota == null || quota == 0) {
      return null;
    }
    if (quota < 0) {
      throw new IllegalArgumentException("cota nao pode ser negativa");
    }
    return quota;
  }

  public String getName() {
    return name;
  }

  public Integer getDailyQuota() {
    return dailyQuota;
  }

  public Integer getWeeklyQuota() {
    return weeklyQuota;
  }

  public boolean hasQuota() {
    return dailyQuota != null || weeklyQuota != null;
  }

  @Override
  public boolean equals(Object obj){
     if (!(obj instanceof Tag tag)) return false;
     return tag.getName().equals(this.name);
  }

  @Override
  public int hashCode(){
    return Objects.hash(this.name);
  }
}

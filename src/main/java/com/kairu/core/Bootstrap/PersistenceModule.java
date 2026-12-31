package com.kairu.core.Bootstrap;

import com.kairu.core.session.InMemorySessionRepository;
import com.kairu.core.session.InMemoryTagRepository;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.TagRepository;

public class PersistenceModule{

  public static SessionRepository initializeInMemorySessionPercistence(){
    return new InMemorySessionRepository();
  }

  public static TagRepository initializeInMemoryTagPersistence(){
    return new InMemoryTagRepository();
  }
}
